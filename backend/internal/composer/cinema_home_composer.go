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
// CINEMA HOME SCREEN COMPOSER
// Produces the exact layout from the HTML design:
//
//  [TopBar glass]
//  [Hero - fullscreen backdrop + scrim + badge + split title + buttons]
//  [Trending Now - horizontal portrait cards (2:3)]
//  [Curated For You - bento grid]
//  [New Releases - horizontal landscape cards]
//  [BottomNav glass]
// ─────────────────────────────────────────────

func BuildCinemaHomeScreen(ctx context.Context, userID string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	navbar := CinemaNavbar("/home")

	sections := []models.UIComponent{
		buildCinemaHero(),
		buildTrendingNowSection(),
		buildCuratedForYouBento(),
		buildNewReleasesSection(),
	}

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		RequestID:     fmt.Sprintf("cinema_home_%d", time.Now().UnixNano()),
		ScreenID:      "cinema_home",
		TTLSeconds:    300,
		Metadata: models.ScreenMetadata{
			UserID:      userID,
			GeneratedAt: time.Now().UTC().Format(time.RFC3339),
			CacheKey:    fmt.Sprintf("cinema:home:%s", userID),
		},
		DesignSystem: ds,
		Navbar:       navbar,
		Screen: models.UIComponent{
			Type:     "container",
			ID:       "cinema_home_screen",
			Version:  1,
			Props:    map[string]interface{}{"scroll_direction": "vertical"},
			Children: sections,
		},
	}
}

// ─────────────────────────────────────────────
// 1. HERO SECTION
// <section class="relative w-full h-[795px]">
//   backdrop image → gradient scrim → badge → split title → description → buttons
// ─────────────────────────────────────────────

func buildCinemaHero() models.UIComponent {
	playPayload, _ := json.Marshal(models.NavigatePayload{Route: "/player/the_last_protocol", Transition: models.NavTransitionNone})
	addPayload, _ := json.Marshal(models.APICallPayload{Method: "POST", URL: "/v1/watchlist", Body: map[string]interface{}{"content_id": "the_last_protocol"}})

	return models.UIComponent{
		Type:    "cinema_hero",
		ID:      "hero_the_last_protocol",
		Version: 1,
		Props: map[string]interface{}{
			// Fullscreen image (h=795px in HTML)
			"backdrop_url": unsplash.Backdrop(0),
			"content_desc": "The Last Protocol backdrop",

			// Gradient: from-background via-background/20 to-transparent (bottom → top)
			"gradient_type": "bottom_scrim",

			// Badge pill: TRENDING NOW
			"badge_text":       "TRENDING NOW",
			"badge_style":      "pill_outline_red", // bg-primary-container/20 border border-primary-container/30

			// Split title: two lines with different colors/sizes
			// Line 1: text-6xl Be Vietnam Pro black tracking-tighter on-background
			// Line 2: text-7xl Be Vietnam Pro black tracking-tighter primary-container (red)
			"title_line1":       "THE LAST",
			"title_line1_style": "hero_title_line1",
			"title_line1_color": "#e2e2e2",

			"title_line2":       "PROTOCOL",
			"title_line2_style": "hero_title_line2",
			"title_line2_color": "#e50914",

			// Description
			"description":       "In a world where digital consciousness is the only currency, one survivor must breach the final firewall to save humanity's legacy.",
			"description_style": "bodySmall",

			// Buttons
			"primary_button_label":  "WATCH NOW",
			"primary_button_icon":   "play_arrow",
			"secondary_button_icon": "add",
		},
		Action: &models.UIAction{Type: "navigate", Payload: playPayload},
		Children: []models.UIComponent{
			// Primary CTA
			{
				Type: "button", ID: "hero_play_btn", Version: 1,
				Props:  map[string]interface{}{"label": "WATCH NOW", "variant": "primary_hero", "icon": "play_arrow"},
				Action: &models.UIAction{Type: "navigate", Payload: playPayload},
			},
			// Secondary: ghost circle add button
			{
				Type: "button", ID: "hero_add_btn", Version: 1,
				Props:  map[string]interface{}{"label": "", "variant": "ghost_circle", "icon": "add"},
				Action: &models.UIAction{Type: "api_call", Payload: addPayload},
			},
		},
		Analytics: &models.Analytics{ComponentName: "cinema_hero", ContentID: "the_last_protocol", SectionIndex: 0},
	}
}

// ─────────────────────────────────────────────
// 2. TRENDING NOW
// flex overflow-x-auto of portrait cards (w-40, aspect-2/3, rounded-xl)
// Header: "Trending Now" left, "See All" right
// ─────────────────────────────────────────────

func buildTrendingNowSection() models.UIComponent {
	cards := []models.UIComponent{
		cinemaPortraitCard("trending_lunar_shadow", "LUNAR SHADOW", "Sci-Fi • 2024",
			unsplash.Poster(0),
			"/detail/lunar_shadow", 0),
		cinemaPortraitCard("trending_nebula_dreams", "NEBULA DREAMS", "Visual • 2024",
			unsplash.Poster(1),
			"/detail/nebula_dreams", 1),
		cinemaPortraitCard("trending_rainy_nights", "RAINY NIGHTS", "Drama • 2023",
			unsplash.Poster(2),
			"/detail/rainy_nights", 2),
	}

	return models.UIComponent{
		Type:    "cinema_section",
		ID:      "section_trending",
		Version: 1,
		Props: map[string]interface{}{
			"title":         "Trending Now",
			"title_style":   "heading3",
			"see_all_label": "See All",
			"see_all_action": map[string]interface{}{
				"type":    "navigate",
				"payload": map[string]string{"route": "/trending"},
			},
		},
		Children: []models.UIComponent{
			{
				Type: "horizontal_carousel", ID: "trending_carousel", Version: 1,
				Props: map[string]interface{}{
					"item_spacing_dp":    16,
					"content_padding_dp": 24,
				},
				Children: cards,
			},
		},
		Analytics: &models.Analytics{ComponentName: "trending_section", SectionIndex: 1},
	}
}

// cinemaPortraitCard — w-40, aspect-2/3, rounded-xl, hover scale-110
func cinemaPortraitCard(id, title, subtitle, imageURL, route string, idx int) models.UIComponent {
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: route, Transition: models.NavTransitionNone})
	return models.UIComponent{
		Type:    "portrait_card",
		ID:      id,
		Version: 1,
		Props: map[string]interface{}{
			"image_url":       imageURL,
			"content_desc":    title,
			"title":           title,
			"subtitle":        subtitle,
			"title_style":     "body",    // text-sm font-medium
			"subtitle_style":  "badge",   // text-[10px] uppercase tracking-wider
			"width_dp":        160,       // w-40 = 160px
			"aspect_ratio":    0.666,     // aspect-[2/3]
			"radius_dp":       8,         // rounded-xl = 8dp in this design
			"hover_animation": "scale_up", // group-hover:scale-110
		},
		Action: &models.UIAction{Type: "navigate", Payload: navPayload},
		Analytics: &models.Analytics{
			ComponentName: "portrait_card",
			ContentID:     id,
			SectionIndex:  1,
			ItemIndex:     idx,
		},
	}
}

// ─────────────────────────────────────────────
// 3. CURATED FOR YOU — BENTO GRID
// grid grid-cols-2 gap-3
//   [col-span-2 h-44] The Director's Cut  (image + gradient + text overlay)
//   [Award Winning Originals]              (surface-container-high card + star icon)
//   [TOP 10 TODAY]                         (primary-container card + auto_awesome icon)
// ─────────────────────────────────────────────

func buildCuratedForYouBento() models.UIComponent {
	return models.UIComponent{
		Type:    "bento_grid",
		ID:      "section_curated",
		Version: 1,
		Props: map[string]interface{}{
			"title":           "Curated For You",
			"title_style":     "heading3",
			"columns":         2,
			"gap_dp": 12, // gap-3 = 12px
		},
		Children: []models.UIComponent{
			buildBentoWideTile(),
			buildBentoAwardCard(),
			buildBentoTop10Card(),
		},
		Analytics: &models.Analytics{ComponentName: "bento_section", SectionIndex: 2},
	}
}

// Wide tile: col-span-2 h-44 — image with left gradient overlay + text
func buildBentoWideTile() models.UIComponent {
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: "/collection/directors_cut", Transition: models.NavTransitionNone})
	return models.UIComponent{
		Type:    "bento_wide_tile",
		ID:      "bento_directors_cut",
		Version: 1,
		Props: map[string]interface{}{
			"image_url":       unsplash.Backdrop(2),
			"content_desc":    "The Director's Cut",
			"height_dp":       176,  // h-44 = 176px
			"span_full_width": true, // col-span-2
			// Left-to-right gradient: from-background/90 via-background/40 to-transparent
			"gradient_type":     "left_fade",
			"badge_text":        "SPECIAL EDITION",
			"badge_style":       "overline_red",
			"title":             "THE DIRECTOR'S\nCUT",
			"title_style":       "heading2",
		},
		Action: &models.UIAction{Type: "navigate", Payload: navPayload},
	}
}

// Bottom-left: surface-container-high card with star icon
func buildBentoAwardCard() models.UIComponent {
	return models.UIComponent{
		Type:    "bento_icon_card",
		ID:      "bento_awards",
		Version: 1,
		Props: map[string]interface{}{
			"background":  "#2a2a2a", // surface-container-high
			"hover_bg":    "#353535", // surface-container-highest on hover
			"icon":        "star",
			"icon_style":  "filled",
			"icon_color":  "#ffb4aa",   // surface-tint
			"icon_bg":     "#131313",   // bg-background
			"text":        "Award Winning Originals",
			"text_style":  "body",
			"text_weight": "bold",
			"height_dp": 176, // h-44
		},
		Action: &models.UIAction{
			Type:    "navigate",
			Payload: marshalPayload(models.NavigatePayload{Route: "/awards", Transition: models.NavTransitionNone}),
		},
	}
}

// Bottom-right: primary-container (red) card with auto_awesome icon
func buildBentoTop10Card() models.UIComponent {
	return models.UIComponent{
		Type:    "bento_icon_card",
		ID:      "bento_top10",
		Version: 1,
		Props: map[string]interface{}{
			"background":   "#e50914",  // primary-container
			"icon":         "auto_awesome",
			"icon_style":   "filled",
			"icon_color":   "#fff7f6",  // on-primary-container
			"icon_bg":      "rgba(255,247,246,0.2)", // on-primary-container/20
			"text":         "TOP 10 TODAY",
			"text_style":   "body",
			"text_color":   "#fff7f6",  // on-primary-container
			"text_weight":  "bold",
			"height_dp":    176,
			"press_scale": 0.98, // active:scale-[0.98]
		},
		Action: &models.UIAction{
			Type:    "navigate",
			Payload: marshalPayload(models.NavigatePayload{Route: "/top10", Transition: models.NavTransitionNone}),
		},
	}
}

// ─────────────────────────────────────────────
// 4. NEW RELEASES
// flex overflow-x-auto of landscape cards (w-64, h-36, rounded-xl)
// ─────────────────────────────────────────────

func buildNewReleasesSection() models.UIComponent {
	cards := []models.UIComponent{
		cinemaLandscapeCard("new_station_zero", "STATION ZERO",
			unsplash.Backdrop(3),
			"/detail/station_zero", 0),
		cinemaLandscapeCard("new_the_frontier", "THE FRONTIER",
			unsplash.Backdrop(4),
			"/detail/the_frontier", 1),
	}

	return models.UIComponent{
		Type:    "cinema_section",
		ID:      "section_new_releases",
		Version: 1,
		Props: map[string]interface{}{
			"title":         "New Releases",
			"title_style":   "heading3",
			"see_all_label": "Explore",
			"see_all_action": map[string]interface{}{
				"type":    "navigate",
				"payload": map[string]string{"route": "/new-releases"},
			},
		},
		Children: []models.UIComponent{
			{
				Type: "horizontal_carousel", ID: "new_releases_carousel", Version: 1,
				Props: map[string]interface{}{
					"item_spacing_dp":    16,
					"content_padding_dp": 24,
				},
				Children: cards,
			},
		},
		Analytics: &models.Analytics{ComponentName: "new_releases_section", SectionIndex: 3},
	}
}

// cinemaLandscapeCard — w-64, h-36, rounded-xl, title overlay at bottom-left
func cinemaLandscapeCard(id, title, imageURL, route string, idx int) models.UIComponent {
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: route, Transition: models.NavTransitionNone})
	return models.UIComponent{
		Type:    "landscape_card",
		ID:      id,
		Version: 1,
		Props: map[string]interface{}{
			"image_url":    imageURL,
			"content_desc": title,
			"title":        title,
			"title_style":  "body",
			"title_weight": "bold",
			"title_color":  "#ffffff",
			"width_dp":     256, // w-64
			"height_dp":    144, // h-36
			"radius_dp":    8,   // rounded-xl
			// Bottom gradient: from-black/80 via-transparent to-transparent
			"gradient_type": "bottom_title_scrim",
		},
		Action: &models.UIAction{Type: "navigate", Payload: navPayload},
		Analytics: &models.Analytics{
			ComponentName: "landscape_card",
			ContentID:     id,
			SectionIndex:  3,
			ItemIndex:     idx,
		},
	}
}
