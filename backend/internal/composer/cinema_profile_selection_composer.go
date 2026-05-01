package composer

import (
	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// PROFILE SELECTION SCREEN COMPOSER
// ─────────────────────────────────────────────

func BuildCinemaProfileSelectionScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()

	profiles := []models.UIComponent{
		buildProfileItem("User 1", "https://api.dicebear.com/7.x/avataaars/svg?seed=User1", false),
		buildProfileItem("User 2", "https://api.dicebear.com/7.x/avataaars/svg?seed=User2", false),
		buildProfileItem("Kids", "https://api.dicebear.com/7.x/avataaars/svg?seed=Kids", true),
		{
			Type: "button",
			ID:   "add_profile",
			Props: map[string]interface{}{
				"icon":    "add",
				"variant": "ghost_circle",
			},
			Style: &models.StyleProps{
				Width: "100dp", Height: "100dp",
			},
		},
	}

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "profile_selection",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "profile_selection_screen",
			Style: &models.StyleProps{
				PaddingTop: 100,
			},
			Children: []models.UIComponent{
				{
					Type: "text",
					ID:   "who_watching_title",
					Props: map[string]interface{}{
						"content":    "Who's Watching?",
						"text_style": "heading1",
					},
					Style: &models.StyleProps{
						PaddingBottom: 48,
					},
				},
				{
					Type: "grid",
					ID:   "profiles_grid",
					Props: map[string]interface{}{
						"columns": 2,
					},
					Children: profiles,
				},
			},
		},
	}
}

func buildProfileItem(name, avatar string, isKid bool) models.UIComponent {
	return models.UIComponent{
		Type: "profile_item",
		ID:   "profile_" + name,
		Props: map[string]interface{}{
			"name":       name,
			"avatar_url": avatar,
			"is_kid":     isKid,
		},
		Action: navigateAction("/home"),
	}
}
