package composer

import (
	"encoding/json"
	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// CINEMA DESIGN SYSTEM
// Exact 1:1 mapping from the HTML Tailwind config
// ─────────────────────────────────────────────
//
// Color mapping from tailwind.config:
//   background             = #131313   (page bg)
//   surface-container-low  = #1b1b1b   (cards, list items)
//   surface-container      = #1f1f1f   (elevated surfaces)
//   surface-container-high = #2a2a2a   (interactive cards)
//   surface-container-highest = #353535 (chips, highest layer)
//   primary-container      = #e50914   (THE red — CTAs, active state)
//   on-primary-container   = #fff7f6   (text on red)
//   on-surface             = #e2e2e2   (primary text)
//   on-surface-variant     = #e9bcb6   (secondary text, metadata)
//   primary (tint)         = #ffb4aa   (links, accents)
//   surface-tint           = #ffb4aa   (icon accent)
//
// Radius mapping (non-standard Tailwind override):
//   DEFAULT = 0.125rem = 2dp
//   lg      = 0.25rem  = 4dp
//   xl      = 0.5rem   = 8dp    ← cards, containers
//   full    = 0.75rem  = 12dp   ← buttons, pills (NOT 9999dp)
//
// Typography:
//   headline font = "Be Vietnam Pro" (display, titles)
//   body font     = "Inter"          (labels, metadata)

func CinemaDesignSystem() models.DesignSystem {
	return models.DesignSystem{
		Version: "cinema_v1",
		Mode:    "dark",
		Colors: models.ColorTokens{
			// Core brand
			Primary:        "#ffb4aa", // tint / links
			PrimaryVariant: "#ff9f93",
			OnPrimary:      "#690003",

			// THE signature red — all CTAs, active states
			// maps to primary-container in Material
			Background:        "#131313",
			Surface:           "#131313",
			SurfaceAlt:        "#1f1f1f",
			OnBackground:      "#e2e2e2",
			OnSurface:         "#e2e2e2",
			OnSurfaceMuted:    "#e9bcb6",
			Error:             "#ffb4ab",
			OnError:           "#690005",
			Success:           "#46D369",
			Warning:           "#F5A623",
			MatchScore:        "#e50914",
			Progress:          "#e50914",
			Overlay:           "rgba(0,0,0,0.8)",
			Shimmer:           "#353535",
			NavbarBackground:  "#000000",
			NavbarActive:      "#e50914",
			NavbarInactive:    "#737373", // neutral-500
			NavbarBadge:       "#e50914",
		},
		Typography: models.TypographyTokens{
			FontFamilySans:  "Be Vietnam Pro, sans-serif",
			FontFamilySerif: "Be Vietnam Pro, serif",
			FontFamilyMono:  "Inter, monospace",
			Styles: map[string]models.TextStyleToken{
				// Be Vietnam Pro — display / editorial
				"hero_title_line1": {FontFamily: "Be Vietnam Pro", FontSize: 56, FontWeight: 900, LineHeight: 50, LetterSpacing: -2},
				"hero_title_line2": {FontFamily: "Be Vietnam Pro", FontSize: 64, FontWeight: 900, LineHeight: 58, LetterSpacing: -2},
				"heading1":         {FontFamily: "Be Vietnam Pro", FontSize: 36, FontWeight: 900, LineHeight: 38, LetterSpacing: -1.5},
				"heading2":         {FontFamily: "Be Vietnam Pro", FontSize: 22, FontWeight: 700, LineHeight: 26, LetterSpacing: -0.5},
				"heading3":         {FontFamily: "Be Vietnam Pro", FontSize: 18, FontWeight: 700, LineHeight: 22},
				// Inter — body / metadata
				"body":             {FontFamily: "Inter", FontSize: 14, FontWeight: 400, LineHeight: 20},
				"bodySmall":        {FontFamily: "Inter", FontSize: 13, FontWeight: 400, LineHeight: 18},
				"caption":          {FontFamily: "Inter", FontSize: 12, FontWeight: 400, LineHeight: 16},
				"label":            {FontFamily: "Inter", FontSize: 11, FontWeight: 700, LineHeight: 14, LetterSpacing: 1.2, AllCaps: true},
				"badge":            {FontFamily: "Inter", FontSize: 10, FontWeight: 700, LineHeight: 12, LetterSpacing: 1.5, AllCaps: true},
				"nav_label":        {FontFamily: "Inter", FontSize: 10, FontWeight: 500, LineHeight: 12, LetterSpacing: 1.5, AllCaps: true},
				"see_all":          {FontFamily: "Inter", FontSize: 11, FontWeight: 700, LineHeight: 14, LetterSpacing: 1.5, AllCaps: true},
				"overline":         {FontFamily: "Inter", FontSize: 10, FontWeight: 700, LineHeight: 12, LetterSpacing: 1.5, AllCaps: true},
			},
		},
		Spacing: models.SpacingTokens{
			Xs: 4, Sm: 8, Md: 16, Lg: 24, Xl: 32, Xxl: 48,
			CardPaddingH:    12,
			CardPaddingV:    12,
			SectionPaddingH: 24,
			SectionHeaderV:  24,
			ItemGap:         16,
		},
		Radius: models.RadiusTokens{
			None: 0,
			Sm:   2,  // DEFAULT
			Md:   4,  // lg
			Lg:   8,  // xl  ← primary card radius
			Xl:   12, // full ← buttons/pills in this design
			Full: 12, // overridden from 9999 to 12dp per tailwind config
			Card:   8,
			Button: 12,
			Badge:  12,
			Avatar: 999,
			Chip:   8,
		},
		Elevation: models.ElevationTokens{
			Flat: 0, Low: 2, Mid: 4, High: 8, Modal: 16,
			Card:   4,
			Navbar: 0,
			TopBar: 0,
			Dialog: 16,
		},
		Components: models.ComponentTokens{
			Button: models.ButtonTokens{
				// Primary: #e50914 red pill
				PrimaryBackground:   "#e50914",
				PrimaryForeground:   "#fff7f6",
				SecondaryBackground: "rgba(53,53,53,0.6)", // surface-container-highest/60
				SecondaryForeground: "#e2e2e2",
				SecondaryBorder:     "rgba(94,63,59,0.2)", // outline-variant/20
				GhostBackground:     "transparent",
				GhostForeground:     "#e2e2e2",
				GhostBorder:         "transparent",
				TextForeground:      "#ffb4aa",
				Height:              56, // h-14 = 56px
				PaddingH:            24,
				FontStyle:           "label",
				Radius:              12, // rounded-full in this design = 12dp
				DisabledAlpha:       0.38,
				RippleColor:         "rgba(255,255,255,0.1)",
			},
			Card: models.CardTokens{
				Background:     "#1f1f1f",
				Radius:         8,
				Elevation:      0,
				PaddingH:       0,
				PaddingV:       0,
				PortraitWidth:  160, // w-40 = 160px
				LandscapeWidth: 256, // w-64 = 256px
			},
			Badge: models.BadgeTokens{
				Background: "rgba(229,9,20,0.2)", // primary-container/20
				Foreground: "#e50914",
				Radius:     12,
				FontStyle:  "badge",
			},
			Chip: models.ChipTokens{
				Background:         "#2a2a2a",
				Foreground:         "#e2e2e2",
				SelectedBackground: "#e50914",
				SelectedForeground: "#fff7f6",
				Border:             "#353535",
				Radius:             8,
				PaddingH:           12,
				FontStyle:          "caption",
			},
			Divider: models.DividerTokens{
				Color:     "#1b1b1b", // using surface-container-low, no visible dividers
				Thickness: 0,         // no-line rule from design system
			},
		},
	}
}

// CinemaNavbar builds navbar for home screen
func CinemaNavbar(activeRoute string) *models.NavbarConfig {
	makeAction := func(route string) *models.UIAction {
		// Deep link standardized: all routes go through /resolve
		payload, _ := json.Marshal(models.NavigatePayload{Route: "/resolve" + route, Transition: models.NavTransitionNone})
		return &models.UIAction{Type: "navigate", Payload: payload}
	}

	homeItems := []models.NavItem{
		{
			ID:         "nav_home",
			Label:      "HOME",
			Route:      "/home",
			Icon:       models.NavIcon{Type: "material", Value: "home"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "home"},
			Action:     makeAction("/home"),
		},
		{
			ID:         "nav_new",
			Label:      "NEW",
			Route:      "/new",
			Icon:       models.NavIcon{Type: "material", Value: "auto_awesome"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "auto_awesome"},
			Action:     makeAction("/new"),
		},
		{
			ID:         "nav_search",
			Label:      "SEARCH",
			Route:      "/search",
			Icon:       models.NavIcon{Type: "material", Value: "search"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "search"},
			Action:     makeAction("/search"),
		},
		{
			ID:         "nav_downloads",
			Label:      "DOWNLOADS",
			Route:      "/downloads",
			Icon:       models.NavIcon{Type: "material", Value: "download"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "download"},
			Action:     makeAction("/downloads"),
		},
	}

	logoImg := models.UIComponent{
		Type: "image", ID: "topbar_cinema_logo", Version: 1,
		Props: map[string]interface{}{
			"url":          "", // use text logo below
			"content_desc": "Cinema",
		},
	}

	// We use a custom cinema_logo component instead of an image
	logoComp := models.UIComponent{
		Type: "cinema_logo", ID: "topbar_logo", Version: 1,
		Props: map[string]interface{}{
			"text":  "CINEMA",
			"icon":  "movie",
			"color": "#e50914",
		},
	}
	_ = logoImg

	return &models.NavbarConfig{
		BottomNav: &models.BottomNavConfig{
			Items:          homeItems,
			ShowLabels:     true,
			LabelStyle:     "nav_label",
			IndicatorStyle: "none",            // no indicator, just color change
			Background:     "rgba(10,10,10,0.8)", // neutral-950/80
			ActiveColor:    "#e50914",
			InactiveColor:  "#737373",
		},
		TopBar: &models.TopBarConfig{
			TitleComponent: &logoComp,
			Actions: []models.TopBarAction{
				{
					ID:     "topbar_search",
					Icon:   models.NavIcon{Type: "material", Value: "search"},
					Label:  "Search",
					Action: makeAction("/search"),
				},
			},
			Transparent: true,
			Elevation:   0,
			Background:  "rgba(10,10,10,0.6)", // neutral-950/60 + backdrop blur
		},
	}
}

// CinemaLibraryNavbar — different items for library screen
func CinemaLibraryNavbar() *models.NavbarConfig {
	nav := CinemaNavbar("/library")
	nav.BottomNav.Items = []models.NavItem{
		{ID: "nav_home", Label: "HOME", Route: "/home",
			Icon: models.NavIcon{Type: "material", Value: "home"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "home"},
			Action: &models.UIAction{Type: "navigate", Payload: marshalPayload(models.NavigatePayload{Route: "/home", Transition: models.NavTransitionNone})}},
		{ID: "nav_browse", Label: "BROWSE", Route: "/browse",
			Icon: models.NavIcon{Type: "material", Value: "explore"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "explore"},
			Action: &models.UIAction{Type: "navigate", Payload: marshalPayload(models.NavigatePayload{Route: "/browse", Transition: models.NavTransitionNone})}},
		{ID: "nav_library", Label: "LIBRARY", Route: "/library",
			Icon: models.NavIcon{Type: "material", Value: "video_library"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "video_library"},
			Action: &models.UIAction{Type: "navigate", Payload: marshalPayload(models.NavigatePayload{Route: "/library", Transition: models.NavTransitionNone})}},
		{ID: "nav_profile", Label: "PROFILE", Route: "/profile",
			Icon: models.NavIcon{Type: "material", Value: "person"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "person"},
			Action: &models.UIAction{Type: "navigate", Payload: marshalPayload(models.NavigatePayload{Route: "/profile", Transition: models.NavTransitionNone})}},
	}
	return nav
}