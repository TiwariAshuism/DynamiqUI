package models

import "encoding/json"

// ─────────────────────────────────────────────
// SCHEMA ENVELOPE
// ─────────────────────────────────────────────

// ScreenResponse is the top-level API response envelope.
type ScreenResponse struct {
	SchemaVersion string          `json:"schema_version"`
	RequestID     string          `json:"request_id"`
	ScreenID      string          `json:"screen_id"`
	TTLSeconds    int             `json:"ttl_seconds"`
	Metadata      ScreenMetadata  `json:"metadata"`
	Screen        UIComponent     `json:"screen"`
}

type ScreenMetadata struct {
	UserID       string `json:"user_id"`
	ABExperiment string `json:"ab_experiment,omitempty"`
	GeneratedAt  string `json:"generated_at"`
	CacheKey     string `json:"cache_key,omitempty"`
}

// ─────────────────────────────────────────────
// BASE COMPONENT
// ─────────────────────────────────────────────

// UIComponent is the universal node in the UI tree.
// All fields are optional except Type and ID.
type UIComponent struct {
	// Core identity
	Type    string `json:"type"`
	ID      string `json:"id"`
	Version int    `json:"version"`

	// Layout & content — use omitempty so unused fields don't bloat JSON
	Style    *StyleProps            `json:"style,omitempty"`
	Props    map[string]interface{} `json:"props,omitempty"` // component-specific data
	Children []UIComponent          `json:"children,omitempty"`

	// Interactivity
	Action *UIAction `json:"action,omitempty"`

	// Resilience
	Fallback   *UIComponent `json:"fallback,omitempty"`
	Visibility *Visibility  `json:"visibility,omitempty"`

	// Observability
	Analytics *Analytics `json:"analytics,omitempty"`
}

// ─────────────────────────────────────────────
// COMPONENT-SPECIFIC PROPS
// ─────────────────────────────────────────────

// TextProps maps to type="text"
type TextProps struct {
	Content   string `json:"content"`
	TextStyle string `json:"text_style"` // heading1|heading2|body|caption|label|overline
	MaxLines  int    `json:"max_lines,omitempty"`
	Color     string `json:"color,omitempty"` // hex or semantic: "primary", "secondary"
}

// ImageProps maps to type="image"
type ImageProps struct {
	URL         string  `json:"url"`
	ContentDesc string  `json:"content_desc"` // accessibility
	AspectRatio float64 `json:"aspect_ratio"` // width/height e.g. 16/9 = 1.777
	Placeholder string  `json:"placeholder,omitempty"` // shimmer|blur_hash
	BlurHash    string  `json:"blur_hash,omitempty"`
	FadeIn      bool    `json:"fade_in"`
}

// BannerProps maps to type="banner" (hero section)
type BannerProps struct {
	BackgroundURL string       `json:"background_url"`
	ContentDesc   string       `json:"content_desc"`
	GradientType  string       `json:"gradient_type"` // bottom_fade|radial|none
	Overlay       []UIComponent `json:"overlay,omitempty"` // layered content
}

// ButtonProps maps to type="button"
type ButtonProps struct {
	Label   string `json:"label"`
	Variant string `json:"variant"` // primary|secondary|ghost|text
	Icon    string `json:"icon,omitempty"` // icon name from design system
	Loading bool   `json:"loading,omitempty"`
}

// CardProps maps to type="card"
type CardProps struct {
	ElevationDP  int    `json:"elevation_dp,omitempty"`
	CornerRadius int    `json:"corner_radius_dp,omitempty"`
	ContentType  string `json:"content_type,omitempty"` // "portrait"|"landscape"|"square"
}

// ListProps maps to type="vertical_list" or "horizontal_carousel"
type ListProps struct {
	// Pagination
	Paginated   bool   `json:"paginated"`
	PageSize    int    `json:"page_size,omitempty"`
	NextPageURL string `json:"next_page_url,omitempty"`
	// Scroll
	InitialIndex int `json:"initial_index,omitempty"`
	// Spacing
	ItemSpacingDP int `json:"item_spacing_dp,omitempty"`
	ContentPaddingDP int `json:"content_padding_dp,omitempty"`
}

// GridProps maps to type="grid"
type GridProps struct {
	Columns      int `json:"columns"`
	ItemSpacingDP int `json:"item_spacing_dp,omitempty"`
}

// SectionProps maps to type="section"
type SectionProps struct {
	Title       string    `json:"title,omitempty"`
	Subtitle    string    `json:"subtitle,omitempty"`
	SeeAllAction *UIAction `json:"see_all_action,omitempty"`
}

// ─────────────────────────────────────────────
// ACTIONS
// ─────────────────────────────────────────────

// UIAction describes what happens on user interaction.
type UIAction struct {
	Type    string          `json:"type"` // navigate|api_call|deep_link|share|dismiss
	Payload json.RawMessage `json:"payload"`
}

// NavTransitionNone disables animated screen transitions on clients that honor [NavigatePayload.Transition].
const NavTransitionNone = "none"

// NavigatePayload for type="navigate"
type NavigatePayload struct {
	Route      string            `json:"route"`
	Params     map[string]string `json:"params,omitempty"`
	Transition string            `json:"transition,omitempty"` // slide|fade|none
}

// APICallPayload for type="api_call"
type APICallPayload struct {
	Method  string            `json:"method"` // GET|POST|DELETE
	URL     string            `json:"url"`
	Body    map[string]interface{} `json:"body,omitempty"`
	Headers map[string]string `json:"headers,omitempty"`
	// Optimistic update: update UI component before response arrives
	OptimisticUpdate *UIComponent `json:"optimistic_update,omitempty"`
}

// DeepLinkPayload for type="deep_link"
type DeepLinkPayload struct {
	URI      string `json:"uri"`
	Fallback string `json:"fallback_url,omitempty"`
}

// ─────────────────────────────────────────────
// CROSS-CUTTING CONCERNS
// ─────────────────────────────────────────────

// StyleProps carries layout/visual overrides
type StyleProps struct {
	// Spacing (dp)
	PaddingTop    int `json:"padding_top,omitempty"`
	PaddingBottom int `json:"padding_bottom,omitempty"`
	PaddingStart  int `json:"padding_start,omitempty"`
	PaddingEnd    int `json:"padding_end,omitempty"`
	MarginTop     int `json:"margin_top,omitempty"`
	MarginBottom  int `json:"margin_bottom,omitempty"`
	// Visual
	BackgroundColor string `json:"background_color,omitempty"`
	CornerRadius    int    `json:"corner_radius,omitempty"`
	// Size
	Width  string `json:"width,omitempty"`  // "match_parent"|"wrap_content"|"120dp"
	Height string `json:"height,omitempty"`
}

// Visibility controls whether a component renders
type Visibility struct {
	// Client-side evaluation rules
	Platforms   []string `json:"platforms,omitempty"`   // android|ios|web
	MinVersion  string   `json:"min_version,omitempty"` // "5.0.0"
	FeatureFlag string   `json:"feature_flag,omitempty"`
	UserTiers   []string `json:"user_tiers,omitempty"` // free|standard|premium
}

// Analytics carries tracking metadata for impression/click events
type Analytics struct {
	ComponentName  string            `json:"component_name"`
	ContentID      string            `json:"content_id,omitempty"`
	SectionIndex   int               `json:"section_index,omitempty"`
	ItemIndex      int               `json:"item_index,omitempty"`
	ExtraData      map[string]string `json:"extra_data,omitempty"`
}
