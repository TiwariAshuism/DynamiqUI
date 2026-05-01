package composer

import (
	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// UTILITY SCREENS COMPOSER
// ─────────────────────────────────────────────

func BuildCinemaErrorScreen(message string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_error",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "error_screen",
			Style: &models.StyleProps{
				PaddingStart: 48, PaddingEnd: 48,
			},
			Children: []models.UIComponent{
				{
					Type: "image",
					ID:   "error_icon",
					Props: map[string]interface{}{
						"url": "https://cdn-icons-png.flaticon.com/512/595/595067.png",
						"aspect_ratio": 1.0,
					},
					Style: &models.StyleProps{Width: "120dp", Height: "120dp", MarginTop: 200},
				},
				{
					Type: "text",
					ID:   "error_title",
					Props: map[string]interface{}{
						"content":    "Oops! Something went wrong",
						"text_style": "heading2",
					},
				},
				{
					Type: "text",
					ID:   "error_msg",
					Props: map[string]interface{}{
						"content":    message,
						"text_style": "body",
					},
				},
				{
					Type: "button",
					ID:   "retry_btn",
					Props: map[string]interface{}{
						"label":   "Try Again",
						"variant": "primary",
					},
					Style: &models.StyleProps{MarginTop: 24},
				},
			},
		},
	}
}

func BuildCinemaLoadingScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_loading",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "loading",
			ID:   "loading_indicator",
			Props: map[string]interface{}{
				"full_page": true,
				"message":   "Loading cinema magic...",
			},
		},
	}
}

func BuildCinemaEmptyStateScreen(title, message string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_empty",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "empty_screen",
			Children: []models.UIComponent{
				textComponent("empty_title", title, "heading2"),
				textComponent("empty_msg", message, "body"),
			},
		},
	}
}
