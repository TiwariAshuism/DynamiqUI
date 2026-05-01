package composer

import (
	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// DISCOVERY SCREENS COMPOSER
// ─────────────────────────────────────────────

func BuildCinemaGenreScreen(genre string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	navbar := CinemaNavbar("/browse")

	// Results for a specific genre
	results := buildSearchResults(genre)

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_genre",
		DesignSystem:  ds,
		Navbar:        navbar,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "genre_screen_" + genre,
			Props: map[string]interface{}{"scroll_direction": "vertical"},
			Children: []models.UIComponent{
				{
					Type: "page_header",
					ID:   "genre_header",
					Props: map[string]interface{}{
						"title":      genre,
						"accent_bar": true,
					},
				},
				results,
			},
		},
	}
}

func BuildCinemaFilterScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_filter",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "filter_screen",
			Style: &models.StyleProps{PaddingStart: 24, PaddingEnd: 24, PaddingTop: 32},
			Children: []models.UIComponent{
				textComponent("filter_title", "Filter & Sort", "heading1"),
			},
		},
	}
}
