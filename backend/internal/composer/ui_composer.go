package composer

import (
	"context"
	"encoding/json"
	"fmt"
	"strings"
	"log/slog"
	"sync"
	"time"

	"sdui-bff/internal/models"
	"sdui-bff/internal/services"
)

const schemaVersion = "2.1.0"

// ─────────────────────────────────────────────
// REQUEST CONTEXT
// ─────────────────────────────────────────────

// ScreenRequest carries everything needed to personalize the screen.
type ScreenRequest struct {
	UserID     string
	Platform   string // android|ios|web
	AppVersion string
	Locale     string
	DeviceType string // phone|tablet
	Params     map[string]string
}

// ─────────────────────────────────────────────
// UI COMPOSER
// ─────────────────────────────────────────────

type UIComposer struct {
	userSvc    services.UserService
	contentSvc services.ContentService
	recSvc     services.RecommendationService
}

func NewUIComposer(u services.UserService, c services.ContentService, r services.RecommendationService) *UIComposer {
	return &UIComposer{userSvc: u, contentSvc: c, recSvc: r}
}

// ComposeHomeScreen orchestrates parallel data fetching and builds the UI tree.
func (uc *UIComposer) ComposeHomeScreen(ctx context.Context, req ScreenRequest) (*models.ScreenResponse, error) {
	// ── Parallel fan-out to downstream services ──────────────────────────────
	type fetchResult struct {
		user          *models.UserProfile
		trending      []models.ContentItem
		continueWatch []models.ContinueWatchingItem
		recRows       []models.RecommendationRow
		errs          []error
	}

	var (
		wg  sync.WaitGroup
		mu  sync.Mutex
		res fetchResult
	)

	fetch := func(fn func()) {
		wg.Add(1)
		go func() {
			defer wg.Done()
			fn()
		}()
	}

	fetch(func() {
		u, err := uc.userSvc.GetProfile(ctx, req.UserID)
		mu.Lock(); defer mu.Unlock()
		if err != nil { res.errs = append(res.errs, fmt.Errorf("user: %w", err)); return }
		res.user = u
	})

	fetch(func() {
		t, err := uc.contentSvc.GetTrending(ctx, 10)
		mu.Lock(); defer mu.Unlock()
		if err != nil { res.errs = append(res.errs, fmt.Errorf("trending: %w", err)); return }
		res.trending = t
	})

	fetch(func() {
		cw, err := uc.contentSvc.GetContinueWatching(ctx, req.UserID)
		mu.Lock(); defer mu.Unlock()
		if err != nil { res.errs = append(res.errs, fmt.Errorf("continue_watching: %w", err)); return }
		res.continueWatch = cw
	})

	// Recommendation fetch depends on user preferences — starts optimistically
	// with default genres, updated if user fetch completes first.
	fetch(func() {
		time.Sleep(5 * time.Millisecond) // slight delay to allow user fetch to likely complete
		mu.Lock()
		genres := []string{"drama", "thriller"} // default
		if res.user != nil {
			genres = res.user.Preferences.Genres
		}
		mu.Unlock()

		rows, err := uc.recSvc.GetPersonalizedRows(ctx, req.UserID, genres)
		mu.Lock(); defer mu.Unlock()
		if err != nil { res.errs = append(res.errs, fmt.Errorf("recs: %w", err)); return }
		res.recRows = rows
	})

	wg.Wait()

	for _, err := range res.errs {
		// Log partial failures — degrade gracefully, don't fail the whole screen
		slog.Warn("Partial fetch failure", "error", err)
	}

	// ── Determine A/B variant ─────────────────────────────────────────────
	heroVariant := "control"
	if res.user != nil {
		if v, ok := res.user.ABGroups["hero_banner_experiment"]; ok {
			heroVariant = v
		}
	}

	// ── Assemble UI tree ─────────────────────────────────────────────────
	sections := []models.UIComponent{}

	// Hero banner (personalized if variant_b)
	if len(res.trending) > 0 {
		sections = append(sections, buildHeroBanner(res.trending[0], heroVariant))
	}

	// Continue Watching (only if user has items)
	if len(res.continueWatch) > 0 {
		sections = append(sections, buildContinueWatchingSection(res.continueWatch))
	}

	// Trending row
	if len(res.trending) > 0 {
		sections = append(sections, buildTrendingSection(res.trending))
	}

	// Personalized recommendation rows
	for _, row := range res.recRows {
		sections = append(sections, buildRecommendationSection(row))
	}

	// Premium upsell (only for free tier users)
	if res.user != nil && res.user.Subscription == models.TierFree {
		sections = append(sections, buildUpsellBanner())
	}

	screen := models.UIComponent{
		Type:    "container",
		ID:      "home_screen",
		Version: 1,
		Props:   map[string]interface{}{"scroll_direction": "vertical"},
		Children: sections,
	}

	userID := req.UserID
	abExp := heroVariant
	if res.user != nil {
		abExp = heroVariant
	}

	return &models.ScreenResponse{
		SchemaVersion: schemaVersion,
		RequestID:     generateRequestID(),
		ScreenID:      "home",
		TTLSeconds:    300,
		Metadata: models.ScreenMetadata{
			UserID:       userID,
			ABExperiment: abExp,
			GeneratedAt:  time.Now().UTC().Format(time.RFC3339),
			CacheKey:     fmt.Sprintf("home:%s:%s", userID, heroVariant),
		},
		Screen: screen,
	}, nil
}

// ─────────────────────────────────────────────
// COMPONENT BUILDERS
// ─────────────────────────────────────────────

func buildHeroBanner(item models.ContentItem, variant string) models.UIComponent {
	overlayChildren := []models.UIComponent{
		textComponent("hero_title", item.Title, "heading1"),
		textComponent("hero_rating", item.Rating+" • "+item.ContentType, "caption"),
	}

	if variant == "variant_b" {
		// Variant B: Add match score badge
		overlayChildren = append(overlayChildren,
			textComponent("match_score", fmt.Sprintf("%d%% Match", item.MatchScore), "label"),
		)
	}

	overlayChildren = append(overlayChildren,
		buttonComponent("hero_play_btn", "▶  Play", "primary", navigateAction("/player/"+item.ID)),
		buttonComponent("hero_info_btn", "ⓘ  More Info", "secondary", navigateAction("/detail/"+item.ID)),
	)

	bannerProps := map[string]interface{}{
		"background_url": item.BackdropURL,
		"content_desc":   item.Title + " backdrop",
		"gradient_type":  "bottom_fade",
		"overlay":        overlayChildren,
	}

	return models.UIComponent{
		Type:    "banner",
		ID:      "hero_banner",
		Version: 1,
		Props:   bannerProps,
		Style:   &models.StyleProps{Height: "400dp"},
		Analytics: &models.Analytics{
			ComponentName: "hero_banner",
			ContentID:     item.ID,
			SectionIndex:  0,
		},
	}
}

func buildContinueWatchingSection(items []models.ContinueWatchingItem) models.UIComponent {
	cards := make([]models.UIComponent, len(items))
	for i, item := range items {
		progressPercent := 0
		if item.DurationSeconds > 0 {
			progressPercent = (item.ProgressSeconds * 100) / item.DurationSeconds
		}

		cards[i] = models.UIComponent{
			Type:    "card",
			ID:      "cw_card_" + item.ID,
			Version: 1,
			Props: map[string]interface{}{
				"content_type": "landscape",
				"elevation_dp": 4,
			},
			Action: navigateAction("/player/" + item.ID + "?resume=true"),
			Children: []models.UIComponent{
				imageComponent("cw_img_"+item.ID, item.BackdropURL, item.Title, 1.777),
				textComponent("cw_title_"+item.ID, item.Title, "body"),
				progressBarComponent("cw_progress_"+item.ID, progressPercent),
				textComponent("cw_subtitle_"+item.ID, subtitleForCW(item), "caption"),
			},
			Analytics: &models.Analytics{
				ComponentName: "continue_watching_card",
				ContentID:     item.ID,
				SectionIndex:  1,
				ItemIndex:     i,
			},
		}
	}

	return sectionComponent("section_continue_watching", "Continue Watching", cards,
		&models.UIAction{Type: "navigate", Payload: marshalPayload(models.NavigatePayload{Route: "/continue-watching", Transition: models.NavTransitionNone})},
		"horizontal_carousel",
	)
}

func buildTrendingSection(items []models.ContentItem) models.UIComponent {
	cards := make([]models.UIComponent, len(items))
	for i, item := range items {
		cards[i] = contentCard("trending_card_"+item.ID, item, "portrait", i, 2)
	}

	return sectionComponent("section_trending", "Trending Now", cards,
		&models.UIAction{Type: "navigate", Payload: marshalPayload(models.NavigatePayload{Route: "/trending", Transition: models.NavTransitionNone})},
		"horizontal_carousel",
	)
}

func buildRecommendationSection(row models.RecommendationRow) models.UIComponent {
	cards := make([]models.UIComponent, len(row.Items))
	for i, item := range row.Items {
		cards[i] = contentCard("rec_card_"+item.ID, item, "portrait", i, 3)
	}

	comp := sectionComponent(
		"section_"+row.RowID,
		row.Title,
		cards,
		nil,
		"horizontal_carousel",
	)

	if row.Reason != "" {
		comp.Children = append([]models.UIComponent{
			textComponent("row_reason_"+row.RowID, row.Reason, "caption"),
		}, comp.Children...)
	}

	return comp
}

func buildUpsellBanner() models.UIComponent {
	return models.UIComponent{
		Type:    "container",
		ID:      "upsell_banner",
		Version: 1,
		Style: &models.StyleProps{
			BackgroundColor: "#1a1a2e",
			PaddingTop:      16, PaddingBottom: 16,
			PaddingStart: 16, PaddingEnd: 16,
			CornerRadius: 12,
			MarginTop:    24, MarginBottom: 16,
		},
		Visibility: &models.Visibility{
			UserTiers: []string{"free"},
		},
		Children: []models.UIComponent{
			textComponent("upsell_title", "Unlock Premium", "heading2"),
			textComponent("upsell_body", "Ad-free streaming, 4K Ultra HD, and more.", "body"),
			buttonComponent("upsell_cta", "Upgrade Now", "primary",
				navigateAction("/subscription/upgrade")),
		},
	}
}

// ─────────────────────────────────────────────
// PRIMITIVE COMPONENT FACTORIES
// ─────────────────────────────────────────────

func textComponent(id, content, style string) models.UIComponent {
	return models.UIComponent{
		Type:    "text",
		ID:      id,
		Version: 1,
		Props: map[string]interface{}{
			"content":    content,
			"text_style": style,
		},
	}
}

func imageComponent(id, url, desc string, aspectRatio float64) models.UIComponent {
	return models.UIComponent{
		Type:    "image",
		ID:      id,
		Version: 1,
		Props: map[string]interface{}{
			"url":          url,
			"content_desc": desc,
			"aspect_ratio": aspectRatio,
			"placeholder":  "shimmer",
			"fade_in":      false,
		},
	}
}

func buttonComponent(id, label, variant string, action *models.UIAction) models.UIComponent {
	return models.UIComponent{
		Type:    "button",
		ID:      id,
		Version: 1,
		Props: map[string]interface{}{
			"label":   label,
			"variant": variant,
		},
		Action: action,
	}
}

func progressBarComponent(id string, percent int) models.UIComponent {
	return models.UIComponent{
		Type:    "progress_bar",
		ID:      id,
		Version: 1,
		Props: map[string]interface{}{
			"progress": percent,
			"max":      100,
		},
	}
}

func contentCard(id string, item models.ContentItem, layout string, itemIndex, sectionIndex int) models.UIComponent {
	return models.UIComponent{
		Type:    "card",
		ID:      id,
		Version: 1,
		Props: map[string]interface{}{
			"content_type":     layout,
			"corner_radius_dp": 8,
		},
		Action: navigateAction("/detail/" + item.ID),
		Children: []models.UIComponent{
			imageComponent(id+"_img", item.ThumbnailURL, item.Title, 0.666),
			textComponent(id+"_title", item.Title, "caption"),
		},
		Fallback: &models.UIComponent{
			Type:    "spacer",
			ID:      id + "_fallback",
			Version: 1,
			Props:   map[string]interface{}{"height_dp": 180},
		},
		Analytics: &models.Analytics{
			ComponentName: "content_card",
			ContentID:     item.ID,
			SectionIndex:  sectionIndex,
			ItemIndex:     itemIndex,
		},
	}
}

func sectionComponent(id, title string, children []models.UIComponent, seeAll *models.UIAction, listType string) models.UIComponent {
	sectionProps := map[string]interface{}{"title": title}
	if seeAll != nil {
		seeAll_payload := seeAll
		sectionProps["see_all_action"] = seeAll_payload
	}

	listProps := map[string]interface{}{
		"paginated":          false,
		"item_spacing_dp":    8,
		"content_padding_dp": 16,
	}

	return models.UIComponent{
		Type:    "section",
		ID:      id,
		Version: 1,
		Props:   sectionProps,
		Children: []models.UIComponent{
			{
				Type:     listType,
				ID:       id + "_list",
				Version:  1,
				Props:    listProps,
				Children: children,
			},
		},
	}
}

// ─────────────────────────────────────────────
// ACTION HELPERS
// ─────────────────────────────────────────────

func navigateAction(route string) *models.UIAction {
	// Standardize to deep links via /resolve
	standardizedRoute := route
	if !strings.HasPrefix(route, "/resolve") && strings.HasPrefix(route, "/") {
		standardizedRoute = "/resolve" + route
	}
	return &models.UIAction{
		Type:    "navigate",
		Payload: marshalPayload(models.NavigatePayload{Route: standardizedRoute, Transition: models.NavTransitionNone}),
	}
}

func marshalPayload(v interface{}) json.RawMessage {
	b, _ := json.Marshal(v)
	return b
}

// ─────────────────────────────────────────────
// HELPERS
// ─────────────────────────────────────────────

func subtitleForCW(item models.ContinueWatchingItem) string {
	if item.NextEpisodeTitle != "" {
		return item.NextEpisodeTitle
	}
	remaining := (item.DurationSeconds - item.ProgressSeconds) / 60
	return fmt.Sprintf("%d min remaining", remaining)
}

func generateRequestID() string {
	return fmt.Sprintf("req_%d", time.Now().UnixNano())
}
