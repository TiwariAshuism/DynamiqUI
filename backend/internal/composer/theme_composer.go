package composer

import (
	"sdui-bff/internal/models"
	"sdui-bff/internal/unsplash"
)

// ─────────────────────────────────────────────
// THEME COMPOSER
// ─────────────────────────────────────────────
//
// ThemeComposer builds the DesignSystem token set.
// It is called alongside UIComposer — both run in parallel,
// and their results are merged into ScreenResponseV2.
//
// Token precedence (later overrides earlier):
//   1. Platform defaults  (base light/dark palette)
//   2. Brand overrides    (app brand colors)
//   3. Tier overrides     (premium gets gold accent)
//   4. A/B overrides      (test a new color palette)
//   5. Feature flags      (enable a seasonal theme)

type ThemeComposer struct{}

func NewThemeComposer() *ThemeComposer { return &ThemeComposer{} }

type ThemeRequest struct {
	UserID      string
	Platform    string
	Mode        string // "light" | "dark" | "auto"
	UserTier    models.SubscriptionTier
	ABGroups    map[string]string
	FeatureFlags map[string]bool
}

// BuildDesignSystem composes the full token set for a request.
func (tc *ThemeComposer) BuildDesignSystem(req ThemeRequest) models.DesignSystem {
	// Start with the base dark theme (Netflix-style dark-first)
	ds := baseDarkDesignSystem()

	// Override for light mode if requested
	if req.Mode == "light" {
		applyLightOverrides(&ds)
	}

	// Premium tier — richer gold accent
	if req.UserTier == models.TierPremium {
		applyPremiumOverrides(&ds)
	}

	// A/B: test a new button style
	if variant, ok := req.ABGroups["button_style_experiment"]; ok && variant == "rounded" {
		ds.Components.Button.Radius = 24 // pill buttons
		ds.Radius.Button = 24
	}

	// Feature flag: seasonal theme
	if req.FeatureFlags["seasonal_theme_halloween"] {
		ds.Colors.Primary = "#FF6B00"        // orange
		ds.Colors.PrimaryVariant = "#E55A00"
		ds.Colors.MatchScore = "#FF6B00"
	}

	return ds
}

// BuildNavbar returns the server-driven navbar config.
// Navbar items can change based on user tier (e.g., hide "Downloads" for free users)
// or feature flags (e.g., show "Live" tab when live events are active).
func (tc *ThemeComposer) BuildNavbar(req ThemeRequest) *models.NavbarConfig {
	items := []models.NavItem{
		{
			ID:    "nav_home",
			Label: "Home",
			Route: "/home",
			Icon:       models.NavIcon{Type: "material", Value: "home_outlined"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "home"},
			Action: navigateAction("/home"),
		},
		{
			ID:    "nav_search",
			Label: "Search",
			Route: "/search",
			Icon:       models.NavIcon{Type: "material", Value: "search"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "search"},
			Action: navigateAction("/search"),
		},
		{
			ID:    "nav_my_list",
			Label: "My List",
			Route: "/my-list",
			Icon:       models.NavIcon{Type: "material", Value: "bookmark_outlined"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "bookmark"},
			Action: navigateAction("/my-list"),
		},
	}

	// Downloads tab — only for premium users
	if req.UserTier == models.TierPremium || req.FeatureFlags["downloads_row_enabled"] {
		items = append(items, models.NavItem{
			ID:    "nav_downloads",
			Label: "Downloads",
			Route: "/downloads",
			Icon:       models.NavIcon{Type: "material", Value: "download_outlined"},
			ActiveIcon: models.NavIcon{Type: "material", Value: "download"},
			Action: navigateAction("/downloads"),
		})
	}

	// Profile tab always last
	items = append(items, models.NavItem{
		ID:    "nav_profile",
		Label: "Profile",
		Route: "/profile",
		Icon:       models.NavIcon{Type: "material", Value: "person_outlined"},
		ActiveIcon: models.NavIcon{Type: "material", Value: "person"},
		Action: navigateAction("/profile"),
		// Badge for subscription expiry notice etc.
	})

	// New episode badge on Home if user has unwatched content
	if len(items) > 0 {
		// In production: check if user has new content since last visit
		items[0].Badge = &models.NavBadge{Text: "", Visible: false}
	}

	return &models.NavbarConfig{
		BottomNav: &models.BottomNavConfig{
			Items:          items,
			ShowLabels:     true,
			LabelStyle:     "badge",
			IndicatorStyle: "pill",
		},
		TopBar: &models.TopBarConfig{
			TitleComponent: &models.UIComponent{
				Type:    "image",
				ID:      "topbar_logo",
				Version: 1,
				Props: map[string]interface{}{
					"url":          unsplash.LogoRaster,
					"content_desc": "StreamApp",
					"aspect_ratio": 3.5,
				},
			},
			Actions: []models.TopBarAction{
				{
					ID:     "topbar_cast",
					Icon:   models.NavIcon{Type: "material", Value: "cast"},
					Label:  "Cast",
					Action: &models.UIAction{Type: "dismiss", Payload: nil},
				},
				{
					ID:     "topbar_notifications",
					Icon:   models.NavIcon{Type: "material", Value: "notifications_outlined"},
					Label:  "Notifications",
					Action: navigateAction("/notifications"),
					Badge:  &models.NavBadge{Text: "3", Visible: true},
				},
			},
			Transparent: true, // overlays the hero banner
			Elevation:   0,
		},
	}
}

// ─────────────────────────────────────────────
// BASE DARK DESIGN SYSTEM (Netflix-style)
// ─────────────────────────────────────────────

func baseDarkDesignSystem() models.DesignSystem {
	return models.DesignSystem{
		Version: "ds_2024_q4_v1",
		Mode:    "dark",
		Colors: models.ColorTokens{
			// Brand
			Primary:        "#E50914",
			PrimaryVariant: "#B81D24",
			OnPrimary:      "#FFFFFF",
			Secondary:       "#FFFFFF",
			OnSecondary:     "#000000",
			// Surfaces
			Background:        "#141414",
			Surface:           "#1F1F1F",
			SurfaceAlt:        "#2D2D2D",
			OnBackground:      "#E5E5E5",
			OnSurface:         "#E5E5E5",
			OnSurfaceMuted:    "#9A9A9A",
			// Semantic
			Error:   "#CF6679",
			OnError: "#FFFFFF",
			Success: "#46D369",
			Warning: "#F5A623",
			// Content
			MatchScore:   "#46D369",
			Progress:     "#E50914",
			Overlay:      "rgba(0,0,0,0.85)",
			Shimmer:      "#2D2D2D",
			// Navbar
			NavbarBackground: "#000000",
			NavbarActive:     "#FFFFFF",
			NavbarInactive:   "#6B6B6B",
			NavbarBadge:      "#E50914",
		},
		Typography: models.TypographyTokens{
			FontFamilySans:  "Netflix Sans, Roboto, sans-serif",
			FontFamilySerif: "Georgia, serif",
			FontFamilyMono:  "Roboto Mono, monospace",
			Styles: map[string]models.TextStyleToken{
				"heading1": {FontSize: 28, FontWeight: 700, LineHeight: 34, LetterSpacing: -0.5},
				"heading2": {FontSize: 22, FontWeight: 600, LineHeight: 28, LetterSpacing: -0.25},
				"heading3": {FontSize: 18, FontWeight: 600, LineHeight: 24},
				"body":     {FontSize: 14, FontWeight: 400, LineHeight: 20},
				"bodySmall": {FontSize: 12, FontWeight: 400, LineHeight: 16},
				"caption":  {FontSize: 12, FontWeight: 400, LineHeight: 16, LetterSpacing: 0.2},
				"label":    {FontSize: 12, FontWeight: 600, LineHeight: 16},
				"overline": {FontSize: 10, FontWeight: 500, LineHeight: 14, LetterSpacing: 1.5, AllCaps: true},
				"badge":    {FontSize: 10, FontWeight: 700, LineHeight: 12},
			},
		},
		Spacing: models.SpacingTokens{
			Xs: 4, Sm: 8, Md: 16, Lg: 24, Xl: 32, Xxl: 48,
			CardPaddingH:    8,
			CardPaddingV:    8,
			SectionPaddingH: 16,
			SectionHeaderV:  12,
			ItemGap:         8,
		},
		Radius: models.RadiusTokens{
			None: 0, Sm: 4, Md: 8, Lg: 12, Xl: 16, Full: 999,
			Card: 8, Button: 4, Badge: 999, Avatar: 999, Chip: 999,
		},
		Elevation: models.ElevationTokens{
			Flat: 0, Low: 2, Mid: 4, High: 8, Modal: 16,
			Card: 4, Navbar: 8, TopBar: 0, Dialog: 16,
		},
		Components: models.ComponentTokens{
			Button: models.ButtonTokens{
				PrimaryBackground:   "#E50914",
				PrimaryForeground:   "#FFFFFF",
				SecondaryBackground: "transparent",
				SecondaryForeground: "#FFFFFF",
				SecondaryBorder:     "#FFFFFF",
				GhostBackground:     "transparent",
				GhostForeground:     "#FFFFFF",
				GhostBorder:         "transparent",
				TextForeground:      "#FFFFFF",
				Height:              48,
				PaddingH:            24,
				FontStyle:           "label",
				Radius:              4,
				DisabledAlpha:       0.38,
				RippleColor:         "rgba(255,255,255,0.12)",
			},
			Card: models.CardTokens{
				Background:     "#1F1F1F",
				Radius:         8,
				Elevation:      4,
				PaddingH:       0,
				PaddingV:       0,
				PortraitWidth:  120,
				LandscapeWidth: 240,
			},
			Badge: models.BadgeTokens{
				Background: "#E50914",
				Foreground: "#FFFFFF",
				Radius:     999,
				FontStyle:  "badge",
			},
			Chip: models.ChipTokens{
				Background:         "transparent",
				Foreground:         "#9A9A9A",
				SelectedBackground: "#FFFFFF",
				SelectedForeground: "#000000",
				Border:             "#4A4A4A",
				Radius:             999,
				PaddingH:           12,
				FontStyle:          "caption",
			},
			Divider: models.DividerTokens{
				Color:     "#2D2D2D",
				Thickness: 0.5,
			},
		},
	}
}

// ─────────────────────────────────────────────
// THEME OVERRIDES
// ─────────────────────────────────────────────

func applyLightOverrides(ds *models.DesignSystem) {
	ds.Mode = "light"
	ds.Colors.Background = "#FAFAFA"
	ds.Colors.Surface = "#FFFFFF"
	ds.Colors.SurfaceAlt = "#F0F0F0"
	ds.Colors.OnBackground = "#141414"
	ds.Colors.OnSurface = "#141414"
	ds.Colors.OnSurfaceMuted = "#6B6B6B"
	ds.Colors.Shimmer = "#E0E0E0"
	ds.Colors.NavbarBackground = "#FFFFFF"
	ds.Colors.NavbarActive = "#E50914"
	ds.Colors.NavbarInactive = "#9A9A9A"
	ds.Components.Card.Background = "#FFFFFF"
	ds.Components.Divider.Color = "#E5E5E5"
}

func applyPremiumOverrides(ds *models.DesignSystem) {
	// Premium: gold accent instead of red primary
	ds.Colors.Primary = "#F5A623"
	ds.Colors.PrimaryVariant = "#D4881A"
	ds.Components.Button.PrimaryBackground = "#F5A623"
	ds.Colors.Progress = "#F5A623"
	// Slightly richer surface
	ds.Colors.Surface = "#242424"
	ds.Colors.SurfaceAlt = "#333333"
}
