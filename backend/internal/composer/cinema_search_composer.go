package composer

import (
	"context"
	"fmt"
	"strings"
	"time"

	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// CINEMA SEARCH SCREEN
// Layout:
//   [TopBar]
//   [Search input bar — active with cursor]
//   [Genre chips — horizontal scroll]
//   [Results grid — if query non-empty]
//   [Trending searches — if query empty]
//   [BottomNav]
// ─────────────────────────────────────────────

func BuildCinemaSearchScreen(ctx context.Context, userID, query string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	navbar := CinemaNavbar("/search")

	var sections []models.UIComponent

	// Search input bar
	sections = append(sections, buildSearchInputBar(query))

	// Genre filter chips
	sections = append(sections, buildGenreChips(query))

	if strings.TrimSpace(query) == "" {
		// Empty state: show trending searches
		sections = append(sections, buildTrendingSearches())
	} else {
		// Results grid
		sections = append(sections, buildSearchResults(query))
	}

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		RequestID:     fmt.Sprintf("cinema_search_%d", time.Now().UnixNano()),
		ScreenID:      "cinema_search",
		TTLSeconds:    0, // search never cached
		Metadata: models.ScreenMetadata{
			UserID:      userID,
			GeneratedAt: time.Now().UTC().Format(time.RFC3339),
		},
		DesignSystem: ds,
		Navbar:       navbar,
		Screen: models.UIComponent{
			Type:     "container",
			ID:       "cinema_search_screen",
			Version:  1,
			Props:    map[string]interface{}{"scroll_direction": "vertical"},
			Children: sections,
		},
	}
}

// Search input: type="search_bar" — the Android renderer shows a
// TextField pre-populated with query, wired to navigate on change
func buildSearchInputBar(query string) models.UIComponent {
	return models.UIComponent{
		Type:    "search_bar",
		ID:      "cinema_search_input",
		Version: 1,
		Props: map[string]interface{}{
			"placeholder":      "Search movies, shows...",
			"query":            query,
			"background":       "#1f1f1f",           // surface-container
			"text_color":       "#e2e2e2",
			"placeholder_color": "#737373",
			"radius_dp":        8,
			"icon":             "search",
			"clear_icon":       "close",
			"enter_animation":  "fade_in",
			// The client sends navigate("cinema/search?q=<value>") on text change (debounced 300ms)
			"on_change_action": map[string]interface{}{
				"type":  "navigate",
				"route": "cinema/search",
			},
		},
	}
}

// Horizontal scroll of genre chips
func buildGenreChips(selectedGenre string) models.UIComponent {
	genres := []string{"All", "Action", "Drama", "Sci-Fi", "Thriller", "Comedy", "Horror", "Documentary", "Animation"}
	chips := make([]models.UIComponent, len(genres))
	for i, g := range genres {
		isSelected := g == selectedGenre || (g == "All" && selectedGenre == "")
		payload, _ := marshalPayload(models.NavigatePayload{
			Route: fmt.Sprintf("cinema/search?q=%s", g),
		}), ""
		chips[i] = models.UIComponent{
			Type:    "chip",
			ID:      "genre_chip_" + strings.ToLower(g),
			Version: 1,
			Props: map[string]interface{}{
				"label":    g,
				"selected": isSelected,
			},
			Action: &models.UIAction{Type: "navigate", Payload: payload},
		}
	}
	return models.UIComponent{
		Type:    "horizontal_carousel",
		ID:      "genre_chips",
		Version: 1,
		Props: map[string]interface{}{
			"item_spacing_dp":    8,
			"content_padding_dp": 24,
			"paginated":          false,
			"enter_animation":    "stagger_fade_in",
		},
		Children: chips,
	}
}

// Trending searches — shown when query is empty
func buildTrendingSearches() models.UIComponent {
	trending := []string{"Dune", "Severance", "The Bear", "Andor", "Oppenheimer", "Shogun", "Slow Horses"}
	rows := make([]models.UIComponent, len(trending))
	for i, term := range trending {
		searchPayload, _ := marshalPayload(models.NavigatePayload{
			Route: fmt.Sprintf("cinema/search?q=%s", term),
		}), ""
		rows[i] = models.UIComponent{
			Type:    "search_suggestion_row",
			ID:      fmt.Sprintf("trending_search_%d", i),
			Version: 1,
			Props: map[string]interface{}{
				"label":      term,
				"icon":       "trending_up",
				"rank":       i + 1,
				"text_style": "body",
			},
			Action: &models.UIAction{Type: "navigate", Payload: searchPayload},
		}
	}
	return models.UIComponent{
		Type:    "cinema_section",
		ID:      "section_trending_searches",
		Version: 1,
		Props:   map[string]interface{}{"title": "Trending Searches"},
		Children: []models.UIComponent{{
			Type:     "vertical_list",
			ID:       "trending_list",
			Version:  1,
			Props:    map[string]interface{}{"item_spacing_dp": 0, "content_padding_dp": 0},
			Children: rows,
		}},
	}
}

// Search results grid — 2 column portrait grid
func buildSearchResults(query string) models.UIComponent {
	// In production: call ContentService.Search(ctx, query, limit=20)
	mockResults := generateMockResults(query, 6)
	cards := make([]models.UIComponent, len(mockResults))
	for i, item := range mockResults {
		navPayload, _ := marshalPayload(models.NavigatePayload{Route: "cinema/detail/" + item.ID}), ""
		cards[i] = models.UIComponent{
			Type:    "portrait_card",
			ID:      "search_result_" + item.ID,
			Version: 1,
			Props: map[string]interface{}{
				"image_url":    item.ThumbnailURL,
				"content_desc": item.Title,
				"title":        item.Title,
				"subtitle":     fmt.Sprintf("%s • %d", item.ContentType, item.Year),
				"width_dp":     160.0,
				"aspect_ratio": 0.666,
				"radius_dp":    8.0,
			},
			Action: &models.UIAction{Type: "navigate", Payload: navPayload},
			Analytics: &models.Analytics{
				ComponentName: "search_result_card",
				ContentID:     item.ID,
				ItemIndex:     i,
				ExtraData:     map[string]string{"query": query},
			},
		}
	}

	return models.UIComponent{
		Type:    "cinema_section",
		ID:      "section_search_results",
		Version: 1,
		Props: map[string]interface{}{
			"title": fmt.Sprintf("Results for \"%s\"", query),
		},
		Children: []models.UIComponent{{
			Type:    "grid",
			ID:      "results_grid",
			Version: 1,
			Props: map[string]interface{}{
				"columns":         2,
				"item_spacing_dp": 12,
				"enter_animation": "stagger_fade_in",
			},
			Children: cards,
		}},
	}
}

func generateMockResults(query string, count int) []models.ContentItem {
	items := make([]models.ContentItem, count)
	titles := []string{
		query + ": Origins", "The " + query + " Chronicles",
		"Dark " + query, query + " Rising",
		"Beyond " + query, "Last " + query,
	}
	for i := range items {
		items[i] = models.ContentItem{
			ID:           fmt.Sprintf("search_%s_%d", strings.ToLower(query), i),
			Title:        titles[i%len(titles)],
			ThumbnailURL: fmt.Sprintf("https://cdn.example.com/thumbnails/search_%d.jpg", i+1),
			ContentType:  "movie",
			Year:         2024,
		}
	}
	return items
}
