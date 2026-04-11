package models

// ─────────────────────────────────────────────
// DOMAIN MODELS (internal — not exposed in schema)
// ─────────────────────────────────────────────

type UserProfile struct {
	ID           string
	DisplayName  string
	AvatarURL    string
	Subscription SubscriptionTier
	Preferences  UserPreferences
	ABGroups     map[string]string // experimentName → variantName
}

type SubscriptionTier string

const (
	TierFree     SubscriptionTier = "free"
	TierStandard SubscriptionTier = "standard"
	TierPremium  SubscriptionTier = "premium"
)

type UserPreferences struct {
	Language string
	Genres   []string
	Maturity string // "all"|"teen"|"adult"
}

type ContentItem struct {
	ID           string
	Title        string
	Description  string
	ThumbnailURL string // portrait 2:3
	BackdropURL  string // landscape 16:9
	Year         int
	DurationMins int
	Rating       string
	Genres       []string
	ContentType  string // "movie"|"series"|"short"
	MatchScore   int    // 0-100 recommendation match
}

type ContinueWatchingItem struct {
	ContentItem
	ProgressSeconds  int
	DurationSeconds  int
	LastWatchedAt    string
	NextEpisodeTitle string `json:",omitempty"`
}

type RecommendationRow struct {
	RowID    string
	Title    string
	Reason   string // "Because you watched X" / "Top picks for you"
	Items    []ContentItem
	Strategy string // collaborative|content_based|trending|editorial
}
