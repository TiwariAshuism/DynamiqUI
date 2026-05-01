package composer

import (
	"fmt"
	"sdui-bff/internal/models"
	"sdui-bff/internal/unsplash"
)

// ─────────────────────────────────────────────
// CONTENT SCREENS COMPOSER
// ─────────────────────────────────────────────

func BuildCinemaPlayerScreen(contentID string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_player",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "video_player",
			ID:   "player_" + contentID,
			Props: map[string]interface{}{
				"url":           "https://sample-videos.com/video123/mp4/720/big_buck_bunny_720p_1mb.mp4",
				"title":         titleFromID(contentID),
				"auto_play":     true,
				"thumbnail_url": unsplash.Backdrop(0),
			},
		},
	}
}

func BuildCinemaEpisodesScreen(contentID string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()

	episodes := make([]models.UIComponent, 10)
	for i := 0; i < 10; i++ {
		episodes[i] = models.UIComponent{
			Type: "episode_row",
			ID:   fmt.Sprintf("ep_%s_%d", contentID, i+1),
			Props: map[string]interface{}{
				"episode_number": i + 1,
				"title":          fmt.Sprintf("Episode %d", i+1),
				"duration":       "45m",
				"description":    "In this episode, everything changes for our heroes.",
				"thumbnail_url":  unsplash.Backdrop(i + 10),
			},
		}
	}

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_episodes",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "episodes_screen",
			Props: map[string]interface{}{
				"scroll_direction": "vertical",
			},
			Children: []models.UIComponent{
				{
					Type: "page_header",
					ID:   "episodes_header",
					Props: map[string]interface{}{
						"title": "Episodes",
					},
				},
				{
					Type:     "vertical_list",
					ID:       "episodes_list",
					Children: episodes,
				},
			},
		},
	}
}

func BuildCinemaTrailerScreen(contentID string) *models.ScreenResponseV2 {
	// Reusing player for trailer
	resp := BuildCinemaPlayerScreen(contentID)
	resp.ScreenID = "cinema_trailer"
	resp.Screen.Props["title"] = "Trailer: " + titleFromID(contentID)
	return resp
}
