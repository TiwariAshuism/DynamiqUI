package fallback

import (
	"encoding/json"
	"time"

	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// STATIC FALLBACK SCREEN
// ─────────────────────────────────────────────
//
// When all downstream services are unavailable (total outage), the BFF
// must still return *something* — a blank screen is the worst outcome.
//
// This static fallback:
//   1. Shows a "We're having trouble" banner (honest, not alarming)
//   2. Shows pre-curated "always popular" content (editorial picks, not personalized)
//   3. Displays a "Try again" button that triggers a full reload
//   4. Sets a short TTL (30s) so clients recheck quickly
//
// The static content is embedded at compile time — zero external dependencies.
// In production: update the static content list periodically via a CI job
// that fetches from an S3 bucket / CDN before building the binary.
//
// Fallback deployment checklist:
//   ✓ Never returns a 5xx — always 200 with TTL=30
//   ✓ Schema-valid — passes the schema validator
//   ✓ Visibility rules still apply client-side
//   ✓ Analytics still fire (so we see the outage impact in dashboards)

const FallbackTTL = 30 // seconds

var staticTrendingItems = []models.ContentItem{
	{ID: "fallback_001", Title: "Dune: Part Two", ThumbnailURL: "https://cdn.example.com/fallback/001.jpg", ContentType: "movie", Rating: "PG-13", MatchScore: 90},
	{ID: "fallback_002", Title: "Severance", ThumbnailURL: "https://cdn.example.com/fallback/002.jpg", ContentType: "series", Rating: "TV-MA", MatchScore: 88},
	{ID: "fallback_003", Title: "The Bear", ThumbnailURL: "https://cdn.example.com/fallback/003.jpg", ContentType: "series", Rating: "TV-MA", MatchScore: 87},
	{ID: "fallback_004", Title: "Slow Horses", ThumbnailURL: "https://cdn.example.com/fallback/004.jpg", ContentType: "series", Rating: "TV-MA", MatchScore: 85},
	{ID: "fallback_005", Title: "Andor", ThumbnailURL: "https://cdn.example.com/fallback/005.jpg", ContentType: "series", Rating: "TV-14", MatchScore: 84},
	{ID: "fallback_006", Title: "The Penguin", ThumbnailURL: "https://cdn.example.com/fallback/006.jpg", ContentType: "series", Rating: "TV-MA", MatchScore: 83},
	{ID: "fallback_007", Title: "Oppenheimer", ThumbnailURL: "https://cdn.example.com/fallback/007.jpg", ContentType: "movie", Rating: "R", MatchScore: 82},
	{ID: "fallback_008", Title: "Shogun", ThumbnailURL: "https://cdn.example.com/fallback/008.jpg", ContentType: "series", Rating: "TV-MA", MatchScore: 81},
}

// BuildFallbackScreen returns a minimal but valid ScreenResponse
// that can be served when all downstream services are down.
func BuildFallbackScreen(userID, requestID string) models.ScreenResponse {
	trendingCards := make([]models.UIComponent, len(staticTrendingItems))
	for i, item := range staticTrendingItems {
		payload, _ := json.Marshal(models.NavigatePayload{Route: "/detail/" + item.ID, Transition: "slide"})
		trendingCards[i] = models.UIComponent{
			Type:    "card",
			ID:      "fallback_card_" + item.ID,
			Version: 1,
			Props: map[string]interface{}{
				"content_type":     "portrait",
				"corner_radius_dp": 8,
			},
			Action: &models.UIAction{Type: "navigate", Payload: payload},
			Children: []models.UIComponent{
				{
					Type:    "image",
					ID:      "fallback_img_" + item.ID,
					Version: 1,
					Props: map[string]interface{}{
						"url":          item.ThumbnailURL,
						"content_desc": item.Title,
						"aspect_ratio": 0.666,
						"placeholder":  "shimmer",
						"fade_in":      true,
					},
				},
				{
					Type:    "text",
					ID:      "fallback_title_" + item.ID,
					Version: 1,
					Props: map[string]interface{}{
						"content":    item.Title,
						"text_style": "caption",
					},
				},
			},
			Fallback: &models.UIComponent{
				Type: "spacer", ID: "fallback_card_" + item.ID + "_fb", Version: 1,
				Props: map[string]interface{}{"height_dp": 180},
			},
			Analytics: &models.Analytics{
				ComponentName: "fallback_card",
				ContentID:     item.ID,
				SectionIndex:  1,
				ExtraData:     map[string]string{"fallback": "true"},
			},
		}
	}

	retryPayload, _ := json.Marshal(models.APICallPayload{Method: "GET", URL: "/v1/screen/home"})

	screen := models.UIComponent{
		Type:    "container",
		ID:      "fallback_home_screen",
		Version: 1,
		Props:   map[string]interface{}{"scroll_direction": "vertical"},
		Children: []models.UIComponent{
			// Error banner
			{
				Type:    "container",
				ID:      "fallback_error_banner",
				Version: 1,
				Style: &models.StyleProps{
					BackgroundColor: "#1a1a1a",
					PaddingTop: 24, PaddingBottom: 16,
					PaddingStart: 16, PaddingEnd: 16,
				},
				Children: []models.UIComponent{
					{
						Type:    "text",
						ID:      "fallback_error_title",
						Version: 1,
						Props: map[string]interface{}{
							"content":    "We're having some trouble",
							"text_style": "heading2",
						},
					},
					{
						Type:    "text",
						ID:      "fallback_error_body",
						Version: 1,
						Props: map[string]interface{}{
							"content":    "Showing popular titles while we fix things. Full personalization will be back shortly.",
							"text_style": "body",
						},
					},
					{
						Type:    "button",
						ID:      "fallback_retry_btn",
						Version: 1,
						Props: map[string]interface{}{
							"label":   "Try Again",
							"variant": "secondary",
						},
						Action: &models.UIAction{Type: "api_call", Payload: retryPayload},
					},
				},
			},
			// Static trending section
			{
				Type:    "section",
				ID:      "fallback_trending_section",
				Version: 1,
				Props:   map[string]interface{}{"title": "Popular Right Now"},
				Children: []models.UIComponent{
					{
						Type:    "horizontal_carousel",
						ID:      "fallback_trending_list",
						Version: 1,
						Props: map[string]interface{}{
							"paginated":          false,
							"item_spacing_dp":    8,
							"content_padding_dp": 16,
						},
						Children: trendingCards,
					},
				},
			},
		},
	}

	return models.ScreenResponse{
		SchemaVersion: "2.1.0",
		RequestID:     requestID,
		ScreenID:      "home",
		TTLSeconds:    FallbackTTL,
		Metadata: models.ScreenMetadata{
			UserID:      userID,
			GeneratedAt: time.Now().UTC().Format(time.RFC3339),
			CacheKey:    "home:fallback:static",
		},
		Screen: screen,
	}
}

// IsFallbackResponse returns true if a cached response is the static fallback
// (checked by Android client to show the "limited content" indicator).
func IsFallbackResponse(resp models.ScreenResponse) bool {
	return resp.Screen.ID == "fallback_home_screen"
}
