package handlers

import (
	"encoding/json"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"sync"
	"time"

	"github.com/gin-gonic/gin"
)

// ─────────────────────────────────────────────
// SERVER-SENT EVENTS (SSE) FOR REAL-TIME UPDATES
// ─────────────────────────────────────────────
//
// The home screen is cached for 5 minutes. But some events require
// near-instant UI updates without a full page reload:
//
//   • Content becomes available (new episode drops)
//   • A download completes
//   • A watchlist item changes state
//   • A live event starts (countdown reaches zero)
//   • A/B experiment variant changes mid-session
//
// SSE sends these as ComponentPatch events. The Android client applies
// the patch to its in-memory screen tree without refetching anything.
//
// Why SSE over WebSocket?
//   - SSE is one-directional (server → client) — exactly what we need
//   - Works over standard HTTP/2 (no upgrade negotiation)
//   - Automatic reconnect built into the EventSource spec
//   - Much simpler server implementation than WebSocket
//
// Connection lifecycle:
//   1. App opens: GET /v1/screen/updates?user_id=X
//   2. Server holds connection open
//   3. Server sends events as they occur
//   4. Client applies patches to its local screen tree
//   5. On app background: client closes connection
//   6. On reconnect: client sends Last-Event-ID, server replays missed events

// ─────────────────────────────────────────────
// EVENT TYPES
// ─────────────────────────────────────────────

type SSEEvent struct {
	ID    string      `json:"id"`
	Type  string      `json:"type"` // "component_patch" | "full_refresh" | "ping" | "invalidate"
	Data  interface{} `json:"data"`
	Retry int         `json:"retry,omitempty"` // ms — reconnect delay hint
}

type ComponentPatchEvent struct {
	ComponentID string               `json:"component_id"`
	Operation   string               `json:"operation"` // "replace" | "append" | "remove"
	Component   *ComponentDefinition `json:"component,omitempty"`
	Reason      string               `json:"reason,omitempty"` // "new_episode" | "download_complete"
}

type ComponentDefinition struct {
	Type     string                 `json:"type"`
	ID       string                 `json:"id"`
	Version  int                    `json:"version"`
	Props    map[string]interface{} `json:"props,omitempty"`
	Children []ComponentDefinition  `json:"children,omitempty"`
}

// ─────────────────────────────────────────────
// CLIENT REGISTRY — fan-out events to connected users
// ─────────────────────────────────────────────

type SSEClient struct {
	UserID  string
	Channel chan SSEEvent
	Done    chan struct{}
}

type SSEBroker struct {
	mu      sync.RWMutex
	clients map[string][]*SSEClient // userID → slice of connections (multi-tab/device)
}

func NewSSEBroker() *SSEBroker {
	b := &SSEBroker{clients: make(map[string][]*SSEClient)}
	go b.heartbeat()
	return b
}

func (b *SSEBroker) Register(userID string) *SSEClient {
	client := &SSEClient{
		UserID:  userID,
		Channel: make(chan SSEEvent, 16), // buffer to avoid blocking broadcast
		Done:    make(chan struct{}),
	}
	b.mu.Lock()
	b.clients[userID] = append(b.clients[userID], client)
	b.mu.Unlock()
	slog.Debug("SSE client connected", "user_id", userID, "total_clients", b.totalClients())
	return client
}

func (b *SSEBroker) Unregister(client *SSEClient) {
	b.mu.Lock()
	defer b.mu.Unlock()
	clients := b.clients[client.UserID]
	for i, c := range clients {
		if c == client {
			b.clients[client.UserID] = append(clients[:i], clients[i+1:]...)
			break
		}
	}
	if len(b.clients[client.UserID]) == 0 {
		delete(b.clients, client.UserID)
	}
	close(client.Done)
}

// Send dispatches an event to all connections for a user.
func (b *SSEBroker) Send(userID string, event SSEEvent) {
	b.mu.RLock()
	clients := b.clients[userID]
	b.mu.RUnlock()

	for _, client := range clients {
		select {
		case client.Channel <- event:
		default:
			// Channel full — client is too slow, skip this event
			slog.Warn("SSE channel full, dropping event", "user_id", userID, "event_type", event.Type)
		}
	}
}

// Broadcast sends an event to all connected users (e.g., a global content drop).
func (b *SSEBroker) Broadcast(event SSEEvent) {
	b.mu.RLock()
	allUsers := make([]string, 0, len(b.clients))
	for userID := range b.clients {
		allUsers = append(allUsers, userID)
	}
	b.mu.RUnlock()

	for _, userID := range allUsers {
		b.Send(userID, event)
	}
}

func (b *SSEBroker) totalClients() int {
	count := 0
	for _, clients := range b.clients {
		count += len(clients)
	}
	return count
}

// heartbeat sends a keep-alive ping every 20s to prevent proxy timeouts.
func (b *SSEBroker) heartbeat() {
	ticker := time.NewTicker(20 * time.Second)
	defer ticker.Stop()
	for range ticker.C {
		b.Broadcast(SSEEvent{
			ID:   fmt.Sprintf("ping-%d", time.Now().Unix()),
			Type: "ping",
			Data: map[string]string{"ts": time.Now().UTC().Format(time.RFC3339)},
		})
	}
}

// ─────────────────────────────────────────────
// HTTP HANDLER
// ─────────────────────────────────────────────

type SSEHandler struct {
	broker *SSEBroker
}

func NewSSEHandler() *SSEHandler {
	return &SSEHandler{broker: NewSSEBroker()}
}

// GetBroker exposes the broker so other handlers can publish events.
func (h *SSEHandler) GetBroker() *SSEBroker {
	return h.broker
}

// StreamUpdates handles GET /v1/screen/updates — the SSE connection endpoint.
//
//	@Summary		SSE screen updates
//	@Description	`text/event-stream` — long-lived connection; not viewable as JSON in Swagger "Try it out".
//	@Tags			realtime
//	@Produce		json
//	@Param			X-User-ID	header		string	true	"User identity"
//	@Success		200	{string}	string	"SSE stream"
//	@Failure		401	{object}	map[string]string
//	@Router			/screen/updates [get]
//	@Security		UserIDHeader
func (h *SSEHandler) StreamUpdates(c *gin.Context) {
	userID := c.GetHeader("X-User-ID")
	if userID == "" {
		c.JSON(http.StatusUnauthorized, gin.H{"error": "X-User-ID required"})
		return
	}
	lastEventID := c.GetHeader("Last-Event-ID") // for reconnect replay (future work)
	_ = lastEventID

	// Set SSE headers — must be set before any write
	c.Header("Content-Type", "text/event-stream")
	c.Header("Cache-Control", "no-cache")
	c.Header("Connection", "keep-alive")
	c.Header("X-Accel-Buffering", "no") // disable nginx buffering
	c.Header("Access-Control-Allow-Origin", "*")

	// Register this client
	client := h.broker.Register(userID)
	defer h.broker.Unregister(client)

	// Send a welcome event to confirm connection
	writeSSEEvent(c.Writer, SSEEvent{
		ID:    fmt.Sprintf("connected-%d", time.Now().Unix()),
		Type:  "connected",
		Data:  map[string]string{"user_id": userID, "ts": time.Now().UTC().Format(time.RFC3339)},
		Retry: 3000, // reconnect after 3s if disconnected
	})
	c.Writer.Flush()

	slog.Info("SSE stream opened", "user_id", userID)

	// Stream events until client disconnects
	for {
		select {
		case event := <-client.Channel:
			if err := writeSSEEvent(c.Writer, event); err != nil {
				slog.Debug("SSE write failed — client disconnected", "user_id", userID)
				return
			}
			c.Writer.Flush()

		case <-c.Request.Context().Done():
			slog.Info("SSE stream closed by client", "user_id", userID)
			return
		}
	}
}

// writeSSEEvent writes a single event in the SSE wire format.
// Format:
//   id: <event-id>
//   event: <event-type>
//   data: <json-payload>
//   retry: <ms>
//   (blank line)
func writeSSEEvent(w io.Writer, event SSEEvent) error {
	data, err := json.Marshal(event.Data)
	if err != nil {
		return err
	}

	lines := []string{}
	if event.ID != "" {
		lines = append(lines, fmt.Sprintf("id: %s\n", event.ID))
	}
	lines = append(lines, fmt.Sprintf("event: %s\n", event.Type))
	lines = append(lines, fmt.Sprintf("data: %s\n", data))
	if event.Retry > 0 {
		lines = append(lines, fmt.Sprintf("retry: %d\n", event.Retry))
	}
	lines = append(lines, "\n") // blank line terminates the event

	for _, line := range lines {
		if _, err := fmt.Fprint(w, line); err != nil {
			return err
		}
	}
	return nil
}

// ─────────────────────────────────────────────
// PUBLISH HELPERS — called by other handlers when state changes
// ─────────────────────────────────────────────

// PublishDownloadComplete sends a patch to update the "Downloads" section.
func (h *SSEHandler) PublishDownloadComplete(userID, contentID, contentTitle string) {
	h.broker.Send(userID, SSEEvent{
		ID:   fmt.Sprintf("download-%s-%d", contentID, time.Now().Unix()),
		Type: "component_patch",
		Data: ComponentPatchEvent{
			ComponentID: "section_downloads",
			Operation:   "replace",
			Reason:      "download_complete",
			Component: &ComponentDefinition{
				Type:    "text",
				ID:      "download_complete_toast",
				Version: 1,
				Props:   map[string]interface{}{"content": contentTitle + " is ready to watch offline", "text_style": "body"},
			},
		},
	})
}

// PublishFullRefresh tells clients to reload the whole screen (e.g., after a major content drop).
func (h *SSEHandler) PublishFullRefresh(userID, reason string) {
	h.broker.Send(userID, SSEEvent{
		ID:   fmt.Sprintf("refresh-%d", time.Now().Unix()),
		Type: "full_refresh",
		Data: map[string]string{"reason": reason},
	})
}

// PublishCacheInvalidate tells clients their cached screen is stale.
func (h *SSEHandler) PublishCacheInvalidate(userID, cacheKey string) {
	h.broker.Send(userID, SSEEvent{
		ID:   fmt.Sprintf("invalidate-%d", time.Now().Unix()),
		Type: "invalidate",
		Data: map[string]string{"cache_key": cacheKey},
	})
}
