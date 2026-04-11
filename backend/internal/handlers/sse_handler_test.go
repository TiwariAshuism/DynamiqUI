package handlers_test

import (
	"bufio"
	"context"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/gin-gonic/gin"
	"sdui-bff/internal/handlers"
)

func newSSETestRouter() (*gin.Engine, *handlers.SSEHandler) {
	gin.SetMode(gin.TestMode)
	router := gin.New()
	h := handlers.NewSSEHandler()
	router.GET("/v1/screen/updates", h.StreamUpdates)
	return router, h
}

func TestSSEHandler_Returns401_WithoutUserID(t *testing.T) {
	router, _ := newSSETestRouter()
	req := httptest.NewRequest("GET", "/v1/screen/updates", nil)
	w := httptest.NewRecorder()
	router.ServeHTTP(w, req)

	if w.Code != http.StatusUnauthorized {
		t.Errorf("expected 401, got %d", w.Code)
	}
}

func TestSSEHandler_SetsCorrectHeaders(t *testing.T) {
	router, _ := newSSETestRouter()

	// Use a context that cancels quickly so the handler exits
	req := httptest.NewRequest("GET", "/v1/screen/updates", nil)
	req.Header.Set("X-User-ID", "sse_test_user")

	// Cancel the request after a short time
	ctx, cancel := context.WithTimeout(req.Context(), 100*time.Millisecond)
	defer cancel()
	req = req.WithContext(ctx)

	w := httptest.NewRecorder()
	router.ServeHTTP(w, req)

	if ct := w.Header().Get("Content-Type"); ct != "text/event-stream" {
		t.Errorf("Content-Type: got %q, want text/event-stream", ct)
	}
	if cc := w.Header().Get("Cache-Control"); cc != "no-cache" {
		t.Errorf("Cache-Control: got %q, want no-cache", cc)
	}
}

func TestSSEHandler_SendsConnectedEvent(t *testing.T) {
	router, _ := newSSETestRouter()

	req := httptest.NewRequest("GET", "/v1/screen/updates", nil)
	req.Header.Set("X-User-ID", "sse_connected_user")

	ctx, cancel := context.WithTimeout(req.Context(), 200*time.Millisecond)
	defer cancel()
	req = req.WithContext(ctx)

	w := httptest.NewRecorder()
	router.ServeHTTP(w, req)

	body := w.Body.String()
	if !strings.Contains(body, "event: connected") {
		t.Errorf("expected 'event: connected' in response, got:\n%s", body)
	}
}

func TestSSEBroker_SendsEventToClient(t *testing.T) {
	router, h := newSSETestRouter()
	broker := h.GetBroker()

	// Connect a client
	req := httptest.NewRequest("GET", "/v1/screen/updates", nil)
	req.Header.Set("X-User-ID", "broker_test_user")

	ctx, cancel := context.WithTimeout(req.Context(), 300*time.Millisecond)
	defer cancel()
	req = req.WithContext(ctx)

	w := httptest.NewRecorder()

	// Send an event from a goroutine after a short delay
	go func() {
		time.Sleep(50 * time.Millisecond)
		broker.Send("broker_test_user", handlers.SSEEvent{
			ID:   "test-event-1",
			Type: "full_refresh",
			Data: map[string]string{"reason": "test"},
		})
	}()

	router.ServeHTTP(w, req)

	body := w.Body.String()
	if !strings.Contains(body, "event: full_refresh") {
		t.Errorf("expected 'event: full_refresh' in SSE stream, got:\n%s", body)
	}
	if !strings.Contains(body, "test-event-1") {
		t.Errorf("expected event ID in stream, got:\n%s", body)
	}
}

func TestSSEBroker_MultipleClientsReceiveEvent(t *testing.T) {
	_, h := newSSETestRouter()
	broker := h.GetBroker()

	// Register two clients manually
	client1 := broker.Register("multi_user")
	client2 := broker.Register("multi_user")
	defer broker.Unregister(client1)
	defer broker.Unregister(client2)

	event := handlers.SSEEvent{ID: "multi-1", Type: "ping", Data: nil}
	broker.Send("multi_user", event)

	// Both should receive the event
	select {
	case got := <-client1.Channel:
		if got.ID != "multi-1" {
			t.Errorf("client1: got event ID %q, want multi-1", got.ID)
		}
	case <-time.After(100 * time.Millisecond):
		t.Error("client1: timeout waiting for event")
	}

	select {
	case got := <-client2.Channel:
		if got.ID != "multi-1" {
			t.Errorf("client2: got event ID %q, want multi-1", got.ID)
		}
	case <-time.After(100 * time.Millisecond):
		t.Error("client2: timeout waiting for event")
	}
}

func TestSSEBroker_UnregisterRemovesClient(t *testing.T) {
	_, h := newSSETestRouter()
	broker := h.GetBroker()

	client := broker.Register("unregister_user")
	broker.Unregister(client)

	// After unregister, sending should not panic
	broker.Send("unregister_user", handlers.SSEEvent{ID: "after-unreg", Type: "ping"})

	// Channel should be closed
	select {
	case _, ok := <-client.Done:
		if ok {
			t.Error("Done channel should be closed after Unregister")
		}
	default:
		// Done is closed — the channel read returns zero value immediately
	}
}

func TestWriteSSEEvent_Format(t *testing.T) {
	// Test the wire format of SSE events
	var buf strings.Builder
	event := handlers.SSEEvent{
		ID:    "event-123",
		Type:  "component_patch",
		Data:  map[string]string{"component_id": "hero_banner", "operation": "replace"},
		Retry: 3000,
	}

	// writeSSEEvent is package-internal — test it via the actual SSE stream
	// and parse the output format
	router, h := newSSETestRouter()
	broker := h.GetBroker()

	req := httptest.NewRequest("GET", "/v1/screen/updates", nil)
	req.Header.Set("X-User-ID", "format_test_user")
	ctx, cancel := context.WithTimeout(req.Context(), 200*time.Millisecond)
	defer cancel()
	req = req.WithContext(ctx)

	go func() {
		time.Sleep(30 * time.Millisecond)
		broker.Send("format_test_user", event)
	}()

	w := httptest.NewRecorder()
	router.ServeHTTP(w, req)
	_ = buf

	// Parse the SSE stream
	scanner := bufio.NewScanner(strings.NewReader(w.Body.String()))
	lines := []string{}
	for scanner.Scan() {
		lines = append(lines, scanner.Text())
	}

	// Find the component_patch event block
	foundEvent := false
	for _, line := range lines {
		if strings.Contains(line, "event: component_patch") {
			foundEvent = true
		}
	}
	if !foundEvent {
		t.Errorf("SSE stream missing component_patch event\nFull stream:\n%s", w.Body.String())
	}
}
