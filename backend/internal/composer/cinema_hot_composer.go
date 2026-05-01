package composer

import (
	"sdui-bff/internal/models"
	"sdui-bff/internal/unsplash"
	"time"
)

// ─────────────────────────────────────────────
// NEW & HOT SCREEN COMPOSER
// ─────────────────────────────────────────────

func BuildCinemaHotScreen(userID string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	navbar := CinemaNavbar("/hot")

	sections := []models.UIComponent{
		buildHotSection("Coming Soon", "coming_soon"),
		buildHotSection("Everyone's Watching", "everyone_watching"),
		buildHotSection("Top 10 Games", "top_10_games"),
	}

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_hot",
		DesignSystem:  ds,
		Navbar:       navbar,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "hot_screen",
			Props: map[string]interface{}{
				"scroll_direction": "vertical",
			},
			Children: sections,
		},
	}
}

func buildHotSection(title, id string) models.UIComponent {
	return models.UIComponent{
		Type: "cinema_section",
		ID:   "section_" + id,
		Props: map[string]interface{}{
			"title":       title,
			"title_style": "heading2",
		},
		Children: []models.UIComponent{
			{
				Type: "vertical_list",
				ID:   id + "_list",
				Children: []models.UIComponent{
					buildHotItem(id + "_item_1"),
					buildHotItem(id + "_item_2"),
				},
			},
		},
	}
}

func buildHotItem(id string) models.UIComponent {
	return models.UIComponent{
		Type: "hot_item",
		ID:   id,
		Props: map[string]interface{}{
			"thumbnail_url": unsplash.Backdrop(int(time.Now().UnixNano() % 50)),
			"title":         "The Next Big Thing",
			"release_date":  "Coming June 15",
			"description":   "A thrilling new series that will keep you on the edge of your seat.",
		},
		Style: &models.StyleProps{
			MarginBottom: 24,
		},
	}
}
