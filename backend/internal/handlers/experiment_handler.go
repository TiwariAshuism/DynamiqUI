package handlers

import (
	"encoding/json"
	"log/slog"
	"net/http"
	"time"

	"github.com/gin-gonic/gin"
)

// ─────────────────────────────────────────────
// A/B EXPERIMENT REPORTING API
// ─────────────────────────────────────────────
//
// The BFF assigns A/B variants server-side (baked into the screen JSON).
// The Android client reports back two events:
//
//  1. Exposure:   "I rendered variant_b of hero_banner_experiment"
//                 → confirms the experiment was seen, not just assigned
//
//  2. Conversion: "User clicked Play on the hero banner"
//                 → the metric you're measuring the experiment against
//
// Why report exposures separately from assignments?
// A user might be assigned to variant_b but never open the app that day.
// Counting assignments as exposures inflates sample sizes and dilutes results.
// Only count users who actually saw the variant.

// ─────────────────────────────────────────────
// REQUEST / RESPONSE MODELS
// ─────────────────────────────────────────────

type ExposureEvent struct {
	UserID         string            `json:"user_id"`
	ExperimentName string            `json:"experiment_name"`
	Variant        string            `json:"variant"`
	Platform       string            `json:"platform"`
	AppVersion     string            `json:"app_version"`
	SchemaVersion  string            `json:"schema_version"`
	OccurredAt     string            `json:"occurred_at"` // ISO8601 from client
	ReceivedAt     string            `json:"received_at"` // set by server
	SessionID      string            `json:"session_id,omitempty"`
	Metadata       map[string]string `json:"metadata,omitempty"`
}

type ConversionEvent struct {
	UserID         string            `json:"user_id"`
	ExperimentName string            `json:"experiment_name"`
	Variant        string            `json:"variant"`
	EventName      string            `json:"event_name"`  // "hero_play_click", "hero_info_click"
	ComponentID    string            `json:"component_id,omitempty"`
	ContentID      string            `json:"content_id,omitempty"`
	Platform       string            `json:"platform"`
	OccurredAt     string            `json:"occurred_at"`
	ReceivedAt     string            `json:"received_at"`
	SessionID      string            `json:"session_id,omitempty"`
	Metadata       map[string]string `json:"metadata,omitempty"`
}

// BatchEventRequest allows sending multiple events in one call
// (reduces network overhead — Android batches and sends every 30s)
type BatchEventRequest struct {
	Exposures   []ExposureEvent   `json:"exposures,omitempty"`
	Conversions []ConversionEvent `json:"conversions,omitempty"`
}

// ─────────────────────────────────────────────
// HANDLER
// ─────────────────────────────────────────────

type ExperimentHandler struct {
	// In production: inject an experiment reporting client
	// (LaunchDarkly Events API, Statsig, or internal pipeline)
	// For now: logs structured events that a Kafka consumer can pick up
}

func NewExperimentHandler() *ExperimentHandler {
	return &ExperimentHandler{}
}

// BatchEvents POST /v1/experiments/events — batch exposure + conversion events
//
//	@Summary		Batch experiment events
//	@Tags			experiments
//	@Accept			json
//	@Produce		json
//	@Param			X-User-ID	header		string				true	"User identity"
//	@Param			body		body		BatchEventRequest	true	"Exposures and/or conversions"
//	@Success		202	{object}	map[string]interface{}
//	@Failure		400	{object}	map[string]string
//	@Router			/experiments/events [post]
//	@Security		UserIDHeader
func (h *ExperimentHandler) BatchEvents(c *gin.Context) {
	var req BatchEventRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{"error": err.Error()})
		return
	}

	userID := c.GetHeader("X-User-ID")
	requestID := c.GetString("request_id")
	now := time.Now().UTC().Format(time.RFC3339)

	// Validate and enrich exposures
	for i := range req.Exposures {
		e := &req.Exposures[i]
		if e.ExperimentName == "" || e.Variant == "" {
			c.JSON(http.StatusBadRequest, gin.H{
				"error": "exposure missing experiment_name or variant",
				"index": i,
			})
			return
		}
		e.ReceivedAt = now
		if e.UserID == "" {
			e.UserID = userID
		}

		// Emit as structured log — consumed by experiment analytics pipeline
		slog.Info("experiment_exposure",
			"user_id", e.UserID,
			"experiment", e.ExperimentName,
			"variant", e.Variant,
			"platform", e.Platform,
			"app_version", e.AppVersion,
			"occurred_at", e.OccurredAt,
			"request_id", requestID,
		)
	}

	// Validate and enrich conversions
	for i := range req.Conversions {
		conv := &req.Conversions[i]
		if conv.ExperimentName == "" || conv.EventName == "" {
			c.JSON(http.StatusBadRequest, gin.H{
				"error": "conversion missing experiment_name or event_name",
				"index": i,
			})
			return
		}
		conv.ReceivedAt = now
		if conv.UserID == "" {
			conv.UserID = userID
		}

		slog.Info("experiment_conversion",
			"user_id", conv.UserID,
			"experiment", conv.ExperimentName,
			"variant", conv.Variant,
			"event", conv.EventName,
			"component_id", conv.ComponentID,
			"content_id", conv.ContentID,
			"platform", conv.Platform,
			"occurred_at", conv.OccurredAt,
			"request_id", requestID,
		)
	}

	c.JSON(http.StatusAccepted, gin.H{
		"exposures_received":   len(req.Exposures),
		"conversions_received": len(req.Conversions),
		"request_id":           requestID,
	})
}

// RecordExposure POST /v1/experiments/exposure — single exposure (fast path from app launch)
//
//	@Summary		Record one exposure
//	@Tags			experiments
//	@Accept			json
//	@Produce		json
//	@Param			X-User-ID	header		string			true	"User identity"
//	@Param			body		body		ExposureEvent	true	"Exposure payload"
//	@Success		202	{object}	map[string]bool
//	@Failure		400	{object}	map[string]string
//	@Router			/experiments/exposure [post]
//	@Security		UserIDHeader
func (h *ExperimentHandler) RecordExposure(c *gin.Context) {
	var event ExposureEvent
	if err := c.ShouldBindJSON(&event); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{"error": err.Error()})
		return
	}
	event.ReceivedAt = time.Now().UTC().Format(time.RFC3339)
	if event.UserID == "" {
		event.UserID = c.GetHeader("X-User-ID")
	}

	slog.Info("experiment_exposure",
		"user_id", event.UserID,
		"experiment", event.ExperimentName,
		"variant", event.Variant,
		"platform", event.Platform,
	)
	c.JSON(http.StatusAccepted, gin.H{"recorded": true})
}

// GetResults GET /v1/experiments/results/:experimentName — live experiment results
// (simplified — in production this queries a stats service)
//
//	@Summary		Experiment results (demo)
//	@Tags			experiments
//	@Produce		json
//	@Param			experimentName	path		string	true	"Experiment name"
//	@Success		200	{object}	map[string]interface{}
//	@Router			/experiments/results/{experimentName} [get]
//	@Security		UserIDHeader
func (h *ExperimentHandler) GetResults(c *gin.Context) {
	experimentName := c.Param("experimentName")

	// In production: query your stats service for CTR, conversion rate, significance
	results := gin.H{
		"experiment_name": experimentName,
		"status":          "running",
		"started_at":      "2024-01-10T00:00:00Z",
		"variants": []gin.H{
			{
				"variant":         "control",
				"exposures":       15420,
				"conversions":     1847,
				"conversion_rate": 0.1198,
				"p_value":         nil,
			},
			{
				"variant":         "variant_b",
				"exposures":       15380,
				"conversions":     1973,
				"conversion_rate": 0.1283,
				"relative_lift":   "7.1%",
				"p_value":         0.023,
				"significant":     true,
			},
		},
		"note": "p < 0.05 achieved. Consider shipping variant_b.",
	}

	c.JSON(http.StatusOK, results)
}

// Ensure json is used
var _ = json.Marshal
