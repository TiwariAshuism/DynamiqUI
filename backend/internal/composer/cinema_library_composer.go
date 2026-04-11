package composer

import (
	"encoding/json"
	"fmt"
	"sdui-bff/internal/models"
	"sdui-bff/internal/unsplash"
	"time"
)

// ─────────────────────────────────────────────
// CINEMA LIBRARY SCREEN
// Exact layout from Screen 4 (library HTML):
//
//   [TopBar]
//   [Page Header "My Library" + red underline accent]
//   [My List — horizontal portrait scroll]
//   [Downloads — vertical list with progress]
//   [Recently Viewed — 2x2 grid with progress overlay]
//   [BottomNav — Home, Browse, Library(active), Profile]
// ─────────────────────────────────────────────

func BuildCinemaLibraryScreen(userID string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	navbar := CinemaLibraryNavbar()

	sections := []models.UIComponent{
		buildLibraryPageHeader(),
		buildMyListSection(),
		buildDownloadsSection(),
		buildRecentlyViewedSection(),
	}

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		RequestID:     fmt.Sprintf("cinema_library_%d", time.Now().UnixNano()),
		ScreenID:      "cinema_library",
		TTLSeconds:    120,
		Metadata: models.ScreenMetadata{
			UserID:      userID,
			GeneratedAt: time.Now().UTC().Format(time.RFC3339),
		},
		DesignSystem: ds,
		Navbar:       navbar,
		Screen: models.UIComponent{
			Type:     "container",
			ID:       "cinema_library_screen",
			Version:  1,
			Props:    map[string]interface{}{"scroll_direction": "vertical"},
			Children: sections,
		},
	}
}

// ─────────────────────────────────────────────
// PAGE HEADER
// "My Library" in Be Vietnam Pro black + red 4px underline bar
// ─────────────────────────────────────────────

func buildLibraryPageHeader() models.UIComponent {
	return models.UIComponent{
		Type:    "page_header",
		ID:      "library_header",
		Version: 1,
		Props: map[string]interface{}{
			"title":            "My Library",
			"title_style":      "heading1",    // font-headline font-black text-4xl tracking-tighter uppercase
			"accent_bar":       true,          // h-1 w-12 bg-primary-container mt-2
			"accent_color":     "#e50914",
			"accent_width_dp": 48,
		},
	}
}

// ─────────────────────────────────────────────
// MY LIST — horizontal portrait scroll
// Same portrait card but adds hover overlay with play_circle icon
// ─────────────────────────────────────────────

func buildMyListSection() models.UIComponent {
	cards := []models.UIComponent{
		cinemaLibraryPortraitCard("my_list_1", "The Last Protocol",
			unsplash.Poster(10),
			"/player/the_last_protocol", 0),
		cinemaLibraryPortraitCard("my_list_2", "Whisper in the Dark",
			unsplash.Poster(11),
			"/player/whisper_dark", 1),
		cinemaLibraryPortraitCard("my_list_3", "Cinema Paradiso",
			unsplash.Poster(12),
			"/player/cinema_paradiso", 2),
	}

	return models.UIComponent{
		Type:    "cinema_section",
		ID:      "section_my_list",
		Version: 1,
		Props: map[string]interface{}{
			"title":         "My List",
			"title_style":   "heading3",
			"title_caps":    true, // uppercase
			"see_all_label": "VIEW ALL",
			"see_all_action": map[string]interface{}{
				"type": "navigate", "payload": map[string]string{"route": "/my-list"},
			},
		},
		Children: []models.UIComponent{
			{
				Type: "horizontal_carousel", ID: "my_list_carousel", Version: 1,
				Props: map[string]interface{}{
					"item_spacing_dp":    16,
					"content_padding_dp": 24,
				},
				Children: cards,
			},
		},
	}
}

// Library portrait card — same dimensions but with hover play overlay
func cinemaLibraryPortraitCard(id, title, imageURL, route string, idx int) models.UIComponent {
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: route, Transition: models.NavTransitionNone})
	return models.UIComponent{
		Type:    "portrait_card",
		ID:      id,
		Version: 1,
		Props: map[string]interface{}{
			"image_url":        imageURL,
			"content_desc":     title,
			"title":            title,
			"title_style":      "body",
			"width_dp":         144, // w-36 in library
			"aspect_ratio":     0.666,
			"radius_dp":        2,   // rounded-sm = 2px per this design config
			"show_play_overlay": true, // hover reveals play_circle icon
			"hover_animation":  "scale_up",
		},
		Action: &models.UIAction{Type: "navigate", Payload: navPayload},
		Analytics: &models.Analytics{ComponentName: "library_portrait_card", ContentID: id, ItemIndex: idx},
	}
}

// ─────────────────────────────────────────────
// DOWNLOADS — vertical list
// Each item: thumbnail (aspect-video, w-20, rounded-lg) + title + size/status + progress bar + action icon
// ─────────────────────────────────────────────

func buildDownloadsSection() models.UIComponent {
	downloadPayload, _ := json.Marshal(models.APICallPayload{Method: "POST", URL: "/v1/downloads/velocity_pause"})
	return models.UIComponent{
		Type:    "cinema_section",
		ID:      "section_downloads",
		Version: 1,
		Props: map[string]interface{}{
			"title":       "Downloads",
			"title_style": "heading3",
			"title_caps":  true,
		},
		Children: []models.UIComponent{
			{
				Type: "vertical_list", ID: "downloads_list", Version: 1,
				Props: map[string]interface{}{
					"item_spacing_dp":    16,
					"content_padding_dp": 0,
				},
				Children: []models.UIComponent{
					// Item 1: Velocity Redline — in progress (85%)
					{
						Type: "download_item", ID: "download_velocity", Version: 1,
						Props: map[string]interface{}{
							"thumbnail_url": unsplash.Poster(30),
							"title":         "Velocity: Redline",
							"meta":           "1.2 GB • 85%",
							"progress":       85,
							"status":         "downloading", // shows pause icon
							"action_icon":    "pause_circle",
							"action_color":   "#ffb4aa", // primary tint
							"progress_color": "#e50914",
						},
						Action: &models.UIAction{Type: "api_call", Payload: downloadPayload},
						Analytics: &models.Analytics{ComponentName: "download_item", ContentID: "velocity_redline"},
					},
					// Item 2: Abyssal Reach — completed
					{
						Type: "download_item", ID: "download_abyssal", Version: 1,
						Props: map[string]interface{}{
							"thumbnail_url": unsplash.Poster(31),
							"title":         "Abyssal Reach",
							"meta":           "2.4 GB • Completed",
							"progress":       100,
							"status":         "complete",
							"action_icon":    "check_circle",
							"action_color":   "#e9bcb6", // on-surface-variant
							"progress_color": "#22c55e", // green-500
						},
						Analytics: &models.Analytics{ComponentName: "download_item", ContentID: "abyssal_reach"},
					},
				},
			},
		},
	}
}

// ─────────────────────────────────────────────
// RECENTLY VIEWED — 2x2 grid
// Each: aspect-video, rounded-xl, image, progress bar at bottom, hover play overlay
// ─────────────────────────────────────────────

func buildRecentlyViewedSection() models.UIComponent {
	items := []models.UIComponent{
		historyCard("history_projector", "Projector Dreams", "45m left",
			unsplash.Backdrop(10),
			40, "/player/projector_dreams?resume=true", 0),
		historyCard("history_storm", "Storm Chaser", "10m left",
			unsplash.Backdrop(11),
			90, "/player/storm_chaser?resume=true", 1),
	}

	return models.UIComponent{
		Type:    "cinema_section",
		ID:      "section_recently_viewed",
		Version: 1,
		Props: map[string]interface{}{
			"title":       "Recently Viewed",
			"title_style": "heading3",
			"title_caps":  true,
		},
		Children: []models.UIComponent{
			{
				Type: "history_grid", ID: "history_grid", Version: 1,
				Props: map[string]interface{}{
					"columns": 2,
					"gap_dp":  16,
				},
				Children: items,
			},
		},
	}
}

func historyCard(id, title, timeLeft, imageURL string, progressPct int, route string, idx int) models.UIComponent {
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: route, Transition: models.NavTransitionNone})
	return models.UIComponent{
		Type:    "history_card",
		ID:      id,
		Version: 1,
		Props: map[string]interface{}{
			"image_url":     imageURL,
			"content_desc":  title,
			"title":         title,
			"title_style":   "badge", // text-xs font-bold
			"subtitle":      timeLeft,
			"subtitle_style": "badge",
			"progress":      progressPct,
			"progress_color": "#e50914",
			"aspect_ratio":  1.777,   // aspect-video
			"radius_dp":     8,       // rounded-xl
			// Hover: black/40 overlay + play_arrow icon at center
			"hover_animation": "reveal_play",
		},
		Action: &models.UIAction{Type: "navigate", Payload: navPayload},
		Analytics: &models.Analytics{ComponentName: "history_card", ContentID: id, ItemIndex: idx},
	}
}
