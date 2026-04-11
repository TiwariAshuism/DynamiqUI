package composer

import (
	"context"
	"encoding/json"
	"fmt"
	"time"

	"sdui-bff/internal/models"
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
	playPayload, _ := json.Marshal(models.NavigatePayload{Route: "/player/the_last_protocol", Transition: "slide"})
	addPayload, _ := json.Marshal(models.APICallPayload{Method: "POST", URL: "/v1/watchlist", Body: map[string]interface{}{"content_id": "the_last_protocol"}})

	return models.UIComponent{
		Type:    "cinema_hero",
		ID:      "hero_the_last_protocol",
		Version: 1,
		Props: map[string]interface{}{
			// Fullscreen image (h=795px in HTML)
			"backdrop_url": "https://lh3.googleusercontent.com/aida-public/AB6AXuDor_Qh_VURUEigI91klj44mM8TtGQPAyiqs6CLMVAktnwJVDj3fSiJZREkBTiMJhDh0FKAQHuf2iWR0qzngq7OHuLpU-mS7Is6w4u_pt_yhp3gCPW5jsbYE00ubf_9lghC38IPFYuawCFeau2-nx8sJPWgoUa0pBFiCJBIqC9NG2CBx62kavxVxjXhf_8-_K_5EQOBPevU1fQ0WpEG6RruQ6jHxCzaDF9XcffKR1zdhUsvMSfS0hD5-Is6wBL3jYgaKGxDp_sjCA",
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

			// Animation hints
			"enter_animation": "fade_slide_up", // content fades + slides up on enter
			"image_parallax":  true,            // image moves slower than scroll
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
			"https://lh3.googleusercontent.com/aida-public/AB6AXuCAzsDu1DxxR_nU3mB_EnGcMV0XzS2kTB3XWlkodnTOwtX1VQtK7C_O1aW3nVmsgpFE5njlUEGi7t-0OJ6fs5K1vIq5DhdmGRtN9KhutEXw3cWNcvJJCSxnCkpjxY1kM1ExKZZ7XIBWfF2ikiB3-dSJRAted9p7hba3geNZAQe9hVv0SjvMKhWkpx34wYe8i5dRD_AfABDGRCymGojTmsAaH44U-wqNzSpQONFWn0DqHPr9-NfP5S1JsxNoAuV12aY2O9F5Tty6Og",
			"/detail/lunar_shadow", 0),
		cinemaPortraitCard("trending_nebula_dreams", "NEBULA DREAMS", "Visual • 2024",
			"https://lh3.googleusercontent.com/aida-public/AB6AXuAj62tHbcT2ygetLxFjuF94R2UCOzGUCctHsJF6F9MmyXYFQxcx6vIje07FfZnZJ4FymZDWtlRdSV0dDYvXcswoeW20M2jOoV1BH3n3gLKT99P9H7n4BDid4LbUrKYl6HEvOAnoHd1hKBAET5xgbXxOvX-45Qp73RouphS5FNQyQrIKj6MmIjALicOTCRb2643wJeAyUzXGUpGquNlZjyOhmusS8friZJxs3IJPkfcPMxgUZBn5qSna7hVDgs22GUpBcfSocQ1K_Q",
			"/detail/nebula_dreams", 1),
		cinemaPortraitCard("trending_rainy_nights", "RAINY NIGHTS", "Drama • 2023",
			"https://lh3.googleusercontent.com/aida-public/AB6AXuDUllGbOKF7--RdHBUO02jqPYIuLdOxg7pc638K4LgeFLFzR5MFlubdK6MIKMP6m99bly8dHlySLzRjEofoVFWOqsbTwpOC0SRtV5geQrT7Oy1Hvm2JuxgJh4y3SjxIBtShlcZ8gqfAU0kXCNHa0QYBr7V8eAQRqhN4ZV8DNY7-DdIRyPfgMCmAV6-_TlVtVWjW86-VVU5OxUgWAD6WkOcM2KmzX5nkalybGnqZOZa8zLN2wG9dcUm8W8C_IV7astT_gW57_0fPyg",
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
			"enter_animation": "stagger_fade_in",
		},
		Children: []models.UIComponent{
			{
				Type: "horizontal_carousel", ID: "trending_carousel", Version: 1,
				Props: map[string]interface{}{
					"item_spacing_dp":    16,
					"content_padding_dp": 24,
					"enter_animation":    "stagger_slide_in",
					"stagger_delay_ms":   80,
				},
				Children: cards,
			},
		},
		Analytics: &models.Analytics{ComponentName: "trending_section", SectionIndex: 1},
	}
}

// cinemaPortraitCard — w-40, aspect-2/3, rounded-xl, hover scale-110
func cinemaPortraitCard(id, title, subtitle, imageURL, route string, idx int) models.UIComponent {
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: route, Transition: "slide"})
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
			"gap_dp":          12, // gap-3 = 12px
			"enter_animation": "fade_in",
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
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: "/collection/directors_cut"})
	return models.UIComponent{
		Type:    "bento_wide_tile",
		ID:      "bento_directors_cut",
		Version: 1,
		Props: map[string]interface{}{
			"image_url":       "https://lh3.googleusercontent.com/aida-public/AB6AXuCQKhob82Vvj4NViPpVx9xcYSQw6nPxeMlsVNpkkQgVmxT-de4XhXPOFim-fG6l3tEebDFeDXsi4XUioDvvz4qwQX9q_VpXjuSU-mGyQ9wX4i6lH5UA7X-gOnRCiexcQgmjlv4uYSukp7HJ5L9o_xgDgErtBBZlGH1p0aPfFKA2rz3v5_2gcOvU0uR2CUoUVm5rHekmetbv36bN_wQcGvN5dagr3eWr7V41d_rYVZg67o00_VqJScDnZW9rfwPeDZvKqUc0z3O5GQ",
			"content_desc":    "The Director's Cut",
			"height_dp":       176,  // h-44 = 176px
			"span_full_width": true, // col-span-2
			// Left-to-right gradient: from-background/90 via-background/40 to-transparent
			"gradient_type":     "left_fade",
			"badge_text":        "SPECIAL EDITION",
			"badge_style":       "overline_red",
			"title":             "THE DIRECTOR'S\nCUT",
			"title_style":       "heading2",
			"enter_animation":   "slide_in_left",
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
			"height_dp":   176,          // h-44
			"enter_animation": "fade_scale_in",
		},
		Action: &models.UIAction{
			Type:    "navigate",
			Payload: marshalPayload(models.NavigatePayload{Route: "/awards"}),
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
			"press_scale":  0.98,       // active:scale-[0.98]
			"enter_animation": "fade_scale_in",
			"animation_delay_ms": 100,
		},
		Action: &models.UIAction{
			Type:    "navigate",
			Payload: marshalPayload(models.NavigatePayload{Route: "/top10"}),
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
			"https://lh3.googleusercontent.com/aida-public/AB6AXuC3nqkKTU86ULOAscQv29QJVYHR6dbo-GzuDq6WTmfU1bGT4xF63V8JjG5ixMUpBePTwahnl0Prbh8lDQ0Ey7eAO66-wDvtkFgrVyAqFcPP7tOSPFsqECD-zXEg20aqtOkA-o6dQeU-w2W6Hqo4OKkbSLgWiig2IdDMiNszUM3iPB_5v9JARJClleQyFCRZJbJeJmv3opOQIjfkGAEazGqtDCWfWhvgF360DWOXWcIoHFZ58REw4W0smD6XeXeYwnOfhR5LvyheDA",
			"/detail/station_zero", 0),
		cinemaLandscapeCard("new_the_frontier", "THE FRONTIER",
			"https://lh3.googleusercontent.com/aida-public/AB6AXuCMtGJPrkWyTWRXvP4Uc1MrwwcLZP14ZT4nQYrmQ22Ct2dMdUyYFKxgaax4J78d81wykpfYppRd9nTMFQX32ftp75A9j_NJudzbA0Vv4oenQc2dbBLMYNHW0xj3sXHLaR8gDTZzw3p1imeSfLQXN-gONWP0DSBey4K7bv5zH3uffS7Grc_CYNktAvO2M5DLupnG_to2YjZgiaAK3fdTXnCL8pZTGcKT2IdCrbl3X0kmfODAOmB_--NbH5UrRRwP6wanGmwiWHS03Q",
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
			"enter_animation": "stagger_fade_in",
		},
		Children: []models.UIComponent{
			{
				Type: "horizontal_carousel", ID: "new_releases_carousel", Version: 1,
				Props: map[string]interface{}{
					"item_spacing_dp":    16,
					"content_padding_dp": 24,
					"enter_animation":    "stagger_slide_in",
					"stagger_delay_ms":   60,
				},
				Children: cards,
			},
		},
		Analytics: &models.Analytics{ComponentName: "new_releases_section", SectionIndex: 3},
	}
}

// cinemaLandscapeCard — w-64, h-36, rounded-xl, title overlay at bottom-left
func cinemaLandscapeCard(id, title, imageURL, route string, idx int) models.UIComponent {
	navPayload, _ := json.Marshal(models.NavigatePayload{Route: route, Transition: "slide"})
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
