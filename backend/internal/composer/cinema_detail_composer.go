package composer

import (
	"context"
	"encoding/json"
	"fmt"
	"time"

	"sdui-bff/internal/models"
	"sdui-bff/internal/unsplash"
)

// ─────────────────────────────────────────────
// CINEMA DETAIL SCREEN
// Layout (matches standard streaming app detail):
//   [TopBar — transparent, back arrow]
//   [Hero backdrop — h-56, image bleed under top bar]
//   [Content metadata — title, year, rating, genre chips]
//   [Action row — Play, Download, My List, Share]
//   [Description]
//   [Cast & Crew chips]
//   [More Like This — horizontal carousel]
//   [BottomNav]
// ─────────────────────────────────────────────

func BuildCinemaDetailScreen(ctx context.Context, userID, contentID string) (*models.ScreenResponseV2, error) {
	ds := CinemaDesignSystem()

	// Top bar: transparent with back arrow (not cinema logo)
	navbar := CinemaNavbar("/detail")
	if navbar.TopBar != nil {
		navbar.TopBar.ShowBack = true
		navbar.TopBar.Transparent = true
		navbar.TopBar.TitleComponent = nil // no logo on detail
		navbar.TopBar.Actions = nil        // no extra actions
	}

	// Mock content data — in production: ContentService.GetByID(ctx, contentID)
	content := mockContentDetail(contentID)

	sections := []models.UIComponent{
		buildDetailHeroCinema(content),
		buildDetailMetadata(content),
		buildDetailActionRow(content, userID),
		buildDetailDescription(content),
		buildDetailCast(content),
		buildDetailMoreLikeThis(content),
	}

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		RequestID:     fmt.Sprintf("cinema_detail_%d", time.Now().UnixNano()),
		ScreenID:      "cinema_detail",
		TTLSeconds:    600,
		Metadata: models.ScreenMetadata{
			UserID:      userID,
			GeneratedAt: time.Now().UTC().Format(time.RFC3339),
			CacheKey:    fmt.Sprintf("cinema:detail:%s", contentID),
		},
		DesignSystem: ds,
		Navbar:       navbar,
		Screen: models.UIComponent{
			Type:     "container",
			ID:       "cinema_detail_screen",
			Version:  1,
			Props:    map[string]interface{}{"scroll_direction": "vertical"},
			Children: sections,
		},
	}, nil
}

// ─────────────────────────────────────────────
// HERO — full width image, h-56, bleeds under top bar
// No text on hero — metadata below image for readability
// ─────────────────────────────────────────────

func buildDetailHeroCinema(c detailContent) models.UIComponent {
	return models.UIComponent{
		Type:    "detail_hero",
		ID:      "detail_hero_" + c.ID,
		Version: 1,
		Props: map[string]interface{}{
			"backdrop_url":    c.BackdropURL,
			"content_desc":    c.Title + " backdrop",
			"height_dp":       280,
			"gradient_type": "bottom_scrim",
		},
	}
}

// ─────────────────────────────────────────────
// METADATA — title (Be Vietnam Pro Black), year · rating · duration, genre chips
// ─────────────────────────────────────────────

func buildDetailMetadata(c detailContent) models.UIComponent {
	genreChips := make([]models.UIComponent, len(c.Genres))
	for i, g := range c.Genres {
		payload, _ := json.Marshal(models.NavigatePayload{
			Route:      fmt.Sprintf("cinema/search?q=%s", g),
			Transition: models.NavTransitionNone,
		})
		genreChips[i] = models.UIComponent{
			Type:    "chip",
			ID:      fmt.Sprintf("genre_%s_%d", c.ID, i),
			Version: 1,
			Props:   map[string]interface{}{"label": g, "selected": false},
			Action:  &models.UIAction{Type: "navigate", Payload: payload},
		}
	}

	return models.UIComponent{
		Type:    "detail_metadata",
		ID:      "detail_meta_" + c.ID,
		Version: 1,
		Props: map[string]interface{}{
			"title":           c.Title,
			"title_style":     "heading1",
			"meta_line":       fmt.Sprintf("%d  •  %s  •  %dmin", c.Year, c.Rating, c.DurationMins),
			"meta_style":      "caption",
			"padding_h_dp":    24,
			"padding_top_dp": 16,
		},
		Children: []models.UIComponent{
			{
				Type: "horizontal_carousel", ID: "genre_chips_" + c.ID, Version: 1,
				Props: map[string]interface{}{
					"item_spacing_dp": 8, "content_padding_dp": 0, "paginated": false,
				},
				Children: genreChips,
			},
		},
	}
}

// ─────────────────────────────────────────────
// ACTION ROW — Play (primary), Download, + My List, Share
// ─────────────────────────────────────────────

func buildDetailActionRow(c detailContent, userID string) models.UIComponent {
	playPayload, _ := json.Marshal(models.NavigatePayload{Route: "player/" + c.ID, Transition: models.NavTransitionNone})
	downloadPayload, _ := json.Marshal(models.APICallPayload{
		Method: "POST", URL: "/v1/downloads/" + c.ID,
	})
	watchlistPayload, _ := json.Marshal(models.APICallPayload{
		Method: "POST", URL: "/v1/watchlist",
		Body: map[string]interface{}{"content_id": c.ID, "user_id": userID},
	})
	sharePayload, _ := json.Marshal(map[string]string{
		"title": c.Title,
		"url":   "https://cinema.example.com/detail/" + c.ID,
	})

	return models.UIComponent{
		Type:    "detail_action_row",
		ID:      "detail_actions_" + c.ID,
		Version: 1,
		Props: map[string]interface{}{
			"padding_h_dp":    24,
			"padding_v_dp":    16,
			"gap_dp": 12,
		},
		Children: []models.UIComponent{
			// Primary: full-width red Play button
			{
				Type: "button", ID: "detail_play_" + c.ID, Version: 1,
				Props:  map[string]interface{}{"label": "WATCH NOW", "variant": "primary_hero", "icon": "play_arrow"},
				Action: &models.UIAction{Type: "navigate", Payload: playPayload},
			},
			// Row of secondary actions
			{
				Type: "container", ID: "detail_secondary_actions_" + c.ID, Version: 1,
				Props: map[string]interface{}{"direction": "horizontal", "gap_dp": 8},
				Children: []models.UIComponent{
					{
						Type: "button", ID: "detail_download_" + c.ID, Version: 1,
						Props:  map[string]interface{}{"label": "Download", "variant": "ghost_icon", "icon": "download"},
						Action: &models.UIAction{Type: "api_call", Payload: downloadPayload},
					},
					{
						Type: "button", ID: "detail_watchlist_" + c.ID, Version: 1,
						Props:  map[string]interface{}{"label": "My List", "variant": "ghost_icon", "icon": "add"},
						Action: &models.UIAction{Type: "api_call", Payload: watchlistPayload},
					},
					{
						Type: "button", ID: "detail_share_" + c.ID, Version: 1,
						Props:  map[string]interface{}{"label": "Share", "variant": "ghost_icon", "icon": "share"},
						Action: &models.UIAction{Type: "share", Payload: sharePayload},
					},
				},
			},
		},
	}
}

// ─────────────────────────────────────────────
// DESCRIPTION
// ─────────────────────────────────────────────

func buildDetailDescription(c detailContent) models.UIComponent {
	return models.UIComponent{
		Type:    "container",
		ID:      "detail_desc_" + c.ID,
		Version: 1,
		Style: &models.StyleProps{PaddingStart: 24, PaddingEnd: 24, PaddingBottom: 16},
		Children: []models.UIComponent{
			{
				Type: "text", ID: "detail_desc_text_" + c.ID, Version: 1,
				Props: map[string]interface{}{
					"content":    c.Description,
					"text_style": "body",
					"max_lines":  4,
				},
			},
		},
	}
}

// ─────────────────────────────────────────────
// CAST chips
// ─────────────────────────────────────────────

func buildDetailCast(c detailContent) models.UIComponent {
	castChips := make([]models.UIComponent, len(c.Cast))
	for i, name := range c.Cast {
		payload, _ := json.Marshal(models.NavigatePayload{
			Route:      fmt.Sprintf("cinema/search?q=%s", name),
			Transition: models.NavTransitionNone,
		})
		castChips[i] = models.UIComponent{
			Type: "chip", ID: fmt.Sprintf("cast_%s_%d", c.ID, i), Version: 1,
			Props:  map[string]interface{}{"label": name, "selected": false},
			Action: &models.UIAction{Type: "navigate", Payload: payload},
		}
	}

	return models.UIComponent{
		Type: "cinema_section", ID: "detail_cast_" + c.ID, Version: 1,
		Props: map[string]interface{}{"title": "Cast & Crew"},
		Children: []models.UIComponent{{
			Type: "horizontal_carousel", ID: "cast_chips_" + c.ID, Version: 1,
			Props: map[string]interface{}{
				"item_spacing_dp": 8, "content_padding_dp": 24, "paginated": false,
			},
			Children: castChips,
		}},
	}
}

// ─────────────────────────────────────────────
// MORE LIKE THIS
// ─────────────────────────────────────────────

func buildDetailMoreLikeThis(c detailContent) models.UIComponent {
	similar := []models.UIComponent{
		cinemaPortraitCard("similar_1_"+c.ID, "NEBULA DREAMS", "Sci-Fi • 2024",
			unsplash.Poster(40),
			"/cinema/detail/nebula_dreams", 0),
		cinemaPortraitCard("similar_2_"+c.ID, "LUNAR SHADOW", "Sci-Fi • 2024",
			unsplash.Poster(41),
			"/cinema/detail/lunar_shadow", 1),
		cinemaPortraitCard("similar_3_"+c.ID, "STATION ZERO", "Drama • 2024",
			unsplash.Poster(42),
			"/cinema/detail/station_zero", 2),
	}

	return models.UIComponent{
		Type: "cinema_section", ID: "detail_more_" + c.ID, Version: 1,
		Props: map[string]interface{}{"title": "More Like This"},
		Children: []models.UIComponent{{
			Type: "horizontal_carousel", ID: "more_carousel_" + c.ID, Version: 1,
			Props: map[string]interface{}{
				"item_spacing_dp": 16, "content_padding_dp": 24,
			},
			Children: similar,
		}},
	}
}

// ─────────────────────────────────────────────
// MOCK DATA
// ─────────────────────────────────────────────

type detailContent struct {
	ID           string
	Title        string
	BackdropURL  string
	Year         int
	Rating       string
	DurationMins int
	Genres       []string
	Description  string
	Cast         []string
}

func mockContentDetail(contentID string) detailContent {
	return detailContent{
		ID:          contentID,
		Title:       titleFromID(contentID),
		BackdropURL: unsplash.Backdrop(0),
		Year:        2024,
		Rating:      "TV-MA",
		DurationMins: 118,
		Genres:      []string{"Sci-Fi", "Thriller", "Action"},
		Description: "In a world where digital consciousness is the only currency, one survivor must breach the final firewall to save humanity's last recorded memories before they're erased forever.",
		Cast:        []string{"Elena Vasquez", "Marcus Chen", "Yuki Tanaka", "Daniel Osei", "Priya Sharma"},
	}
}

func titleFromID(id string) string {
	titles := map[string]string{
		"the_last_protocol": "The Last Protocol",
		"lunar_shadow":      "Lunar Shadow",
		"nebula_dreams":     "Nebula Dreams",
		"station_zero":      "Station Zero",
		"the_frontier":      "The Frontier",
	}
	if t, ok := titles[id]; ok {
		return t
	}
	return id
}
