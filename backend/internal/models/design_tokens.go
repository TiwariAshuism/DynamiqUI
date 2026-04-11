package models

// ─────────────────────────────────────────────
// DESIGN SYSTEM — server-driven design tokens
// ─────────────────────────────────────────────
//
// The ScreenResponse envelope now carries a `design_system` alongside
// the `screen` component tree. This lets the BFF control:
//
//   Colors    — brand palette, semantic roles (primary, surface, error…)
//   Typography — font family, weight, size, line-height per text role
//   Spacing   — a t-shirt sizing scale (xs/sm/md/lg/xl/2xl) in dp
//   Radius    — corner radius variants (none/sm/md/lg/full)
//   Elevation — shadow levels (flat/low/mid/high)
//   Components — variant-specific overrides (button.primary, card.content…)
//   Navbar    — bottom nav items, top bar config, icons, badges
//
// The client compiles these into its theme engine (MaterialTheme in Compose)
// before rendering the first component. Every component then reads from
// LocalDesignTokens rather than hardcoded values.
//
// Use cases:
//   White-label apps — different brand per user segment
//   A/B test new color palette — send variant_b tokens to 50% of users
//   Dark/light mode — server sends the correct palette per device setting
//   Seasonal themes — override brand colors for holidays
//   Per-tier styling — premium users get a richer gold accent

// ─────────────────────────────────────────────
// UPDATED SCREEN RESPONSE ENVELOPE
// ─────────────────────────────────────────────

// ScreenResponse v2 — adds design_system alongside screen
type ScreenResponseV2 struct {
	SchemaVersion string          `json:"schema_version"`
	RequestID     string          `json:"request_id"`
	ScreenID      string          `json:"screen_id"`
	TTLSeconds    int             `json:"ttl_seconds"`
	Metadata      ScreenMetadata  `json:"metadata"`
	DesignSystem  DesignSystem    `json:"design_system"`
	Screen        UIComponent     `json:"screen"`
	// Navbar is separate from `screen` — it persists across screen navigations
	Navbar        *NavbarConfig   `json:"navbar,omitempty"`
}

// ─────────────────────────────────────────────
// DESIGN SYSTEM ROOT
// ─────────────────────────────────────────────

type DesignSystem struct {
	// Version allows clients to cache the design system separately from screens.
	// If version matches the cached token set, skip re-applying to MaterialTheme.
	Version    string          `json:"version"`      // "ds_2024_q1_v3"
	Mode       string          `json:"mode"`         // "light" | "dark" | "auto"
	Colors     ColorTokens     `json:"colors"`
	Typography TypographyTokens `json:"typography"`
	Spacing    SpacingTokens   `json:"spacing"`
	Radius     RadiusTokens    `json:"radius"`
	Elevation  ElevationTokens `json:"elevation"`
	Components ComponentTokens `json:"components"`
}

// ─────────────────────────────────────────────
// COLOR TOKENS
// ─────────────────────────────────────────────

type ColorTokens struct {
	// Brand
	Primary        string `json:"primary"`         // "#E50914"
	PrimaryVariant string `json:"primary_variant"` // "#B81D24"
	OnPrimary      string `json:"on_primary"`      // "#FFFFFF"

	Secondary        string `json:"secondary"`
	SecondaryVariant string `json:"secondary_variant"`
	OnSecondary      string `json:"on_secondary"`

	// Surfaces
	Background   string `json:"background"`    // "#141414"
	Surface      string `json:"surface"`       // "#1F1F1F"
	SurfaceAlt   string `json:"surface_alt"`   // "#2D2D2D" — cards, chips
	OnBackground string `json:"on_background"` // "#E5E5E5"
	OnSurface    string `json:"on_surface"`    // "#E5E5E5"
	OnSurfaceMuted string `json:"on_surface_muted"` // "#9A9A9A"

	// Semantic
	Error        string `json:"error"`
	OnError      string `json:"on_error"`
	Success      string `json:"success"`
	Warning      string `json:"warning"`

	// Content-specific
	MatchScore   string `json:"match_score"`   // "#46D369" Netflix-green
	Progress     string `json:"progress"`      // progress bar fill
	Overlay      string `json:"overlay"`       // hero gradient overlay
	Shimmer      string `json:"shimmer"`       // skeleton loading color

	// Navbar
	NavbarBackground string `json:"navbar_background"`
	NavbarActive     string `json:"navbar_active"`
	NavbarInactive   string `json:"navbar_inactive"`
	NavbarBadge      string `json:"navbar_badge"`
}

// ─────────────────────────────────────────────
// TYPOGRAPHY TOKENS
// ─────────────────────────────────────────────

type TypographyTokens struct {
	// Font families (loaded via Google Fonts or bundled)
	FontFamilySans   string `json:"font_family_sans"`   // "Inter" | "Roboto" | "Netflix Sans"
	FontFamilySerif  string `json:"font_family_serif"`
	FontFamilyMono   string `json:"font_family_mono"`

	// Named text styles — map to Compose TextStyle
	Styles map[string]TextStyleToken `json:"styles"`
	// Keys: "heading1" "heading2" "heading3" "body" "bodySmall" "caption" "label" "overline" "badge"
}

type TextStyleToken struct {
	FontFamily  string  `json:"font_family,omitempty"` // overrides family for this style
	FontSize    float64 `json:"font_size"`    // sp
	FontWeight  int     `json:"font_weight"`  // 400 | 500 | 600 | 700
	LineHeight  float64 `json:"line_height"`  // sp, 0 = auto
	LetterSpacing float64 `json:"letter_spacing"` // sp, can be negative
	AllCaps     bool    `json:"all_caps,omitempty"`
}

// ─────────────────────────────────────────────
// SPACING TOKENS
// ─────────────────────────────────────────────

// SpacingTokens defines a consistent spacing scale in dp.
// Components reference these by name rather than raw dp values.
type SpacingTokens struct {
	Xs  float64 `json:"xs"`  // 4
	Sm  float64 `json:"sm"`  // 8
	Md  float64 `json:"md"`  // 16
	Lg  float64 `json:"lg"`  // 24
	Xl  float64 `json:"xl"`  // 32
	Xxl float64 `json:"xxl"` // 48
	// Content-specific
	CardPaddingH    float64 `json:"card_padding_h"`
	CardPaddingV    float64 `json:"card_padding_v"`
	SectionPaddingH float64 `json:"section_padding_h"`
	SectionHeaderV  float64 `json:"section_header_v"`
	ItemGap         float64 `json:"item_gap"`         // gap between carousel items
}

// ─────────────────────────────────────────────
// RADIUS TOKENS
// ─────────────────────────────────────────────

type RadiusTokens struct {
	None float64 `json:"none"` // 0
	Sm   float64 `json:"sm"`   // 4
	Md   float64 `json:"md"`   // 8
	Lg   float64 `json:"lg"`   // 12
	Xl   float64 `json:"xl"`   // 16
	Full float64 `json:"full"` // 999 (pill)
	// Component-specific overrides
	Card    float64 `json:"card"`
	Button  float64 `json:"button"`
	Badge   float64 `json:"badge"`
	Avatar  float64 `json:"avatar"`
	Chip    float64 `json:"chip"`
}

// ─────────────────────────────────────────────
// ELEVATION TOKENS
// ─────────────────────────────────────────────

type ElevationTokens struct {
	Flat   float64 `json:"flat"`   // 0
	Low    float64 `json:"low"`    // 2
	Mid    float64 `json:"mid"`    // 4
	High   float64 `json:"high"`   // 8
	Modal  float64 `json:"modal"`  // 16
	// Component-specific
	Card     float64 `json:"card"`
	Navbar   float64 `json:"navbar"`
	TopBar   float64 `json:"top_bar"`
	Dialog   float64 `json:"dialog"`
}

// ─────────────────────────────────────────────
// COMPONENT TOKENS — per-variant style overrides
// ─────────────────────────────────────────────

type ComponentTokens struct {
	Button  ButtonTokens  `json:"button"`
	Card    CardTokens    `json:"card"`
	Badge   BadgeTokens   `json:"badge"`
	Input   InputTokens   `json:"input"`
	Chip    ChipTokens    `json:"chip"`
	Divider DividerTokens `json:"divider"`
}

type ButtonTokens struct {
	// Primary variant
	PrimaryBackground    string  `json:"primary_background"`
	PrimaryForeground    string  `json:"primary_foreground"`
	PrimaryBorder        string  `json:"primary_border,omitempty"`
	// Secondary variant
	SecondaryBackground  string  `json:"secondary_background"`
	SecondaryForeground  string  `json:"secondary_foreground"`
	SecondaryBorder      string  `json:"secondary_border"`
	// Ghost variant
	GhostBackground      string  `json:"ghost_background"`
	GhostForeground      string  `json:"ghost_foreground"`
	GhostBorder          string  `json:"ghost_border"`
	// Text variant
	TextForeground       string  `json:"text_foreground"`
	// Shared
	Height               float64 `json:"height"`        // dp
	PaddingH             float64 `json:"padding_h"`     // dp
	FontStyle            string  `json:"font_style"`    // references typography style key
	Radius               float64 `json:"radius"`        // dp — overrides global radius.button
	DisabledAlpha        float64 `json:"disabled_alpha"` // 0.38
	RippleColor          string  `json:"ripple_color"`
}

type CardTokens struct {
	Background    string  `json:"background"`
	Border        string  `json:"border,omitempty"`
	BorderWidth   float64 `json:"border_width,omitempty"`
	Radius        float64 `json:"radius"`
	Elevation     float64 `json:"elevation"`
	PaddingH      float64 `json:"padding_h"`
	PaddingV      float64 `json:"padding_v"`
	// Portrait card (2:3 aspect, content thumbnails)
	PortraitWidth float64 `json:"portrait_width"`   // dp
	// Landscape card (16:9, continue watching)
	LandscapeWidth float64 `json:"landscape_width"`  // dp
}

type BadgeTokens struct {
	Background string  `json:"background"`
	Foreground string  `json:"foreground"`
	Radius     float64 `json:"radius"`
	FontStyle  string  `json:"font_style"`
}

type InputTokens struct {
	Background     string  `json:"background"`
	Foreground     string  `json:"foreground"`
	PlaceholderColor string `json:"placeholder_color"`
	BorderColor    string  `json:"border_color"`
	FocusedBorder  string  `json:"focused_border"`
	Radius         float64 `json:"radius"`
}

type ChipTokens struct {
	Background       string  `json:"background"`
	Foreground       string  `json:"foreground"`
	SelectedBackground string `json:"selected_background"`
	SelectedForeground string `json:"selected_foreground"`
	Border           string  `json:"border"`
	Radius           float64 `json:"radius"`
	PaddingH         float64 `json:"padding_h"`
	FontStyle        string  `json:"font_style"`
}

type DividerTokens struct {
	Color     string  `json:"color"`
	Thickness float64 `json:"thickness"` // dp
}

// ─────────────────────────────────────────────
// NAVBAR CONFIG
// ─────────────────────────────────────────────

type NavbarConfig struct {
	// Bottom navigation
	BottomNav *BottomNavConfig `json:"bottom_nav,omitempty"`
	// Top app bar
	TopBar    *TopBarConfig    `json:"top_bar,omitempty"`
}

type BottomNavConfig struct {
	Items           []NavItem `json:"items"`
	ShowLabels      bool      `json:"show_labels"`
	LabelStyle      string    `json:"label_style"`   // typography key
	IndicatorStyle  string    `json:"indicator_style"` // "pill" | "dot" | "underline" | "none"
	// Tokens (can override global design_system.colors for navbar)
	Background      string    `json:"background,omitempty"`
	ActiveColor     string    `json:"active_color,omitempty"`
	InactiveColor   string    `json:"inactive_color,omitempty"`
}

type NavItem struct {
	ID          string    `json:"id"`
	Label       string    `json:"label"`
	Icon        NavIcon   `json:"icon"`
	ActiveIcon  NavIcon   `json:"active_icon"`
	Route       string    `json:"route"`
	Badge       *NavBadge `json:"badge,omitempty"`
	// Action fired when item is tapped (can be navigate or api_call)
	Action      *UIAction `json:"action"`
}

type NavIcon struct {
	// One of: vector resource name, URL (SVG/PNG), or material icon name
	Type  string `json:"type"`  // "material" | "url" | "vector"
	Value string `json:"value"` // "home" | "https://cdn/icon.svg" | "ic_home"
}

type NavBadge struct {
	Text    string `json:"text,omitempty"` // "NEW" | "3" | "" (dot only)
	Visible bool   `json:"visible"`
}

type TopBarConfig struct {
	// Title component — can be text or an image (logo)
	TitleComponent *UIComponent `json:"title_component,omitempty"`
	// Action buttons on the right
	Actions     []TopBarAction `json:"actions,omitempty"`
	ShowBack    bool           `json:"show_back,omitempty"`
	Transparent bool           `json:"transparent,omitempty"` // overlays content
	Elevation   float64        `json:"elevation,omitempty"`
	Background  string         `json:"background,omitempty"`
}

type TopBarAction struct {
	ID     string    `json:"id"`
	Icon   NavIcon   `json:"icon"`
	Label  string    `json:"label"` // accessibility
	Action *UIAction `json:"action"`
	Badge  *NavBadge `json:"badge,omitempty"`
}
