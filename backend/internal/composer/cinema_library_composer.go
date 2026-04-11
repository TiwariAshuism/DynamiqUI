package composer

import (
	"encoding/json"
	"fmt"
	"sdui-bff/internal/models"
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
			"accent_width_dp":  48,
			"enter_animation":  "fade_slide_down",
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
			"https://lh3.googleusercontent.com/aida-public/AB6AXuB9yllSW_4aO408j4Nde_hHOSybyAHR-S9xYm8uPzRrifC85qO8yL6QAy2y0ZhLDncdhtEWtXxvJgzgBU7NXzsXXDdChzp2FjOS5LW4Amw1CvsR_lWj7s8bx-uHfHZ2eG_8MUPmBaEgJbw-IpBzhuEsc4GuGCQtuFFDwSLjiIBjdPAow309Djs1oIgg_i4xyis8eErZPK0ZbGtLptIbehAMh3G8VYivfLRetZ4vWSDO4fwYax7GQ5YKRDDAGhtqMsE2fzyoxANq2Q",
			"/player/the_last_protocol", 0),
		cinemaLibraryPortraitCard("my_list_2", "Whisper in the Dark",
			"https://lh3.googleusercontent.com/aida-public/AB6AXuBB2_Ibo0w8Fk2qmAwI8kXbXbCkoVsgINtyA_LlFlHfJUZP7rfQBW7yf3E8dnopYfDQiXV4lPsN506Br_lJsBdsQ_K0TEhpBnrBgkVHY_7OZx-91QSqWtH5hV0vUI6tZiJX7HUS5Nb-HR54wokl9UaC5TCWHJJO3k0QT4atjkh76GerPyJj9NrmBBCsjFbm0zJE-NBfY-T2EOxSw5X4xzE4CwlmA7-y_0mCi4SUmlsd78wJQVbADESibejJtYm91uDJRotutcdJcg",
			"/player/whisper_dark", 1),
		cinemaLibraryPortraitCard("my_list_3", "Cinema Paradiso",
			"https://lh3.googleusercontent.com/aida-public/AB6AXuBetnEWw_CJtpm1-yZQB6XFuvQ_m1X29YqsHIMsLcB5WNEbqrg4_VLnaCkr6A5oPvsKO0DhlUKL8C_C0tY99jq5YdvnYUj9E8cdVJL0O5QJS70hqKTML51WMypZBXBG9uk08HZsnZvehy6hp39zXPf0MZIjNOe3I-ItxbDqa5PVnmlw1yRep0AUzvfYvyx8kHSsbIGQYoumpJ-Yu-DNGyEja8uS1w1FvlL0KHPR9KpwKzVAN9SgiKpl--iSwGLpVYg0THID-EWbCw",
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
			"enter_animation": "stagger_fade_in",
		},
		Children: []models.UIComponent{
			{
				Type: "horizontal_carousel", ID: "my_list_carousel", Version: 1,
				Props: map[string]interface{}{
					"item_spacing_dp":    16,
					"content_padding_dp": 24,
					"enter_animation":    "stagger_slide_in",
					"stagger_delay_ms":   60,
				},
				Children: cards,
			},
		},
	}
}

// Library portrait card — same dimensions but with hover play overlay
func cinemaLibraryPortraitCard(id, title, imageURL, route string, idx int) models.UIComponent {
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: route, Transition: "slide"})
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
							"thumbnail_url": "https://lh3.googleusercontent.com/aida-public/AB6AXuCfB_--0fmkF_8UMwLI5EuLzBbpls547yRBEyXnTv4LBNnwF37ShX00cR0ZjOyWdKr3V463k358aKq3W_L-ZadPhsxlDh4C3cb0C1Stu0FFBYgDBNPY1Q7R4sglqu6fgJt3jVpYUwXiElnoyg8UGbehvOL87xsBkUixYp6gmz4JBLA9wGk4CFOdQc2gAwNi31dYT4kt8uZjfmJIt0MRrcvHv1SykEXGUaTecoOz425y2qhaNsUodu0AuXKtBg2Ta0WpoH0ptoxXxg",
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
							"thumbnail_url": "https://lh3.googleusercontent.com/aida-public/AB6AXuBP_2LeWCaoczhJtVBZDQP56o6x96ot6i7yT3z-YJ8ovkt9q6J24TCGJ01eZTepcCMVz5BDXo3ZmDbLQIBd5u3cymVGqIBypMDUDJMPhsq-b6w14UzE1M5hErB-gp9zobgMylELQzK_hcgU4jJ9QCSeXVShnfnQSB1ncI8-J_dZO7YF3Esf_YupnM9rF7QiUxcYZ0ElsVLnp12HleWjKTfJPYmFxlj5AGuAiBHS3VrQPHRlLZqdsXSKWhn-7MwQKfqSKU59xLOHoQ",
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
			"https://lh3.googleusercontent.com/aida-public/AB6AXuCFFqrzy_1DLj3I0E06mf991vPIqgjv2nU5lFooa7Vt-MQO-RVwreche0DZOP6PYmity8-MnEVgskBAbw7Wzd4lyiLFEeGrxXF6Z1Dptim-GsroB-T3sLJKRp-b5aahd9GUGzXBvB0PaMB7bSZN1bALes3_yVFgAfAmHJh7z-kpX1PEJI-NhdkXGZOfUKdLwzcYS30v0xrBfRI3wuBen8tr0SUoIbADmlUMnykz1aH3bkcdxUxKKmXBQVijEiE06aYv-EWy07JOOQ",
			40, "/player/projector_dreams?resume=true", 0),
		historyCard("history_storm", "Storm Chaser", "10m left",
			"https://lh3.googleusercontent.com/aida-public/AB6AXuDGvO9qHSYpqqgU7Y07k95hcWfc5YHjXV18KZD7WQd0JrDqmnmDt6BaeRjHDhfDYXcbHLCsubyJyCugBp4BlPfH2LYa0EVIMJeU6UX-oW8vYdP69LGJ3s_nH9DZPJBabHaUx0bkz9BtaYeNu-b92fSrwdjJ_baGj_qLB3T5x75eRgWdrfxjE6Cak6B5Z6Kl2PR-Qz99Qp59P3cASluOFfwOMYmpK5tZLL_eeHFTqOKe3BdlrU0ydwtFRJZ2U2rYvvuyeZ2LVcTuew",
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
					"columns":        2,
					"gap_dp":         16,
					"enter_animation": "stagger_fade_in",
					"stagger_delay_ms": 80,
				},
				Children: items,
			},
		},
	}
}

func historyCard(id, title, timeLeft, imageURL string, progressPct int, route string, idx int) models.UIComponent {
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: route})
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
