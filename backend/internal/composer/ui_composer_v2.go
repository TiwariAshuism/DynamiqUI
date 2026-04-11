package composer

import (
	"context"
	"encoding/json"
	"fmt"
	"log/slog"
	"sync"
	"time"

	"sdui-bff/internal/models"
	"sdui-bff/internal/services"
)

// ─────────────────────────────────────────────
// FULL SCREEN COMPOSER V2
// Composes screen + design system + navbar in one parallel pass
// ─────────────────────────────────────────────

type UIComposerV2 struct {
	userSvc    services.UserService
	contentSvc services.ContentService
	recSvc     services.RecommendationService
	theme      *ThemeComposer
}

func NewUIComposerV2(u services.UserService, c services.ContentService, r services.RecommendationService) *UIComposerV2 {
	return &UIComposerV2{
		userSvc:    u,
		contentSvc: c,
		recSvc:     r,
		theme:      NewThemeComposer(),
	}
}

// ComposeHomeScreenV2 returns a ScreenResponseV2 with design_system and navbar.
func (uc *UIComposerV2) ComposeHomeScreenV2(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	// ── Parallel fan-out ─────────────────────────────────────────────────
	type result struct {
		user          *models.UserProfile
		trending      []models.ContentItem
		continueWatch []models.ContinueWatchingItem
		recRows       []models.RecommendationRow
		errs          []error
	}

	var wg sync.WaitGroup
	var mu sync.Mutex
	var res result

	fetch := func(fn func()) {
		wg.Add(1)
		go func() { defer wg.Done(); fn() }()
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
		if err != nil { res.errs = append(res.errs, fmt.Errorf("cw: %w", err)); return }
		res.continueWatch = cw
	})

	fetch(func() {
		time.Sleep(5 * time.Millisecond)
		mu.Lock()
		genres := []string{"drama", "thriller"}
		if res.user != nil { genres = res.user.Preferences.Genres }
		mu.Unlock()
		rows, err := uc.recSvc.GetPersonalizedRows(ctx, req.UserID, genres)
		mu.Lock(); defer mu.Unlock()
		if err != nil { res.errs = append(res.errs, fmt.Errorf("recs: %w", err)); return }
		res.recRows = rows
	})

	wg.Wait()
	for _, err := range res.errs {
		slog.Warn("Partial fetch failure", "error", err)
	}

	// ── Determine theme context ──────────────────────────────────────────
	heroVariant := "control"
	var userTier models.SubscriptionTier = models.TierStandard
	abGroups := map[string]string{}
	if res.user != nil {
		if v, ok := res.user.ABGroups["hero_banner_experiment"]; ok { heroVariant = v }
		userTier = res.user.Subscription
		abGroups = res.user.ABGroups
	}

	// Detect dark mode preference from platform/device
	// In production: read from X-Device-Theme header (set by app based on system setting)
	mode := "dark"
	if req.Platform == "web" { mode = "light" }

	// ── Build design system ──────────────────────────────────────────────
	themeReq := ThemeRequest{
		UserID:   req.UserID,
		Platform: req.Platform,
		Mode:     mode,
		UserTier: userTier,
		ABGroups: abGroups,
		FeatureFlags: map[string]bool{
			"downloads_row_enabled": userTier == models.TierPremium,
		},
	}
	designSystem := uc.theme.BuildDesignSystem(themeReq)
	navbar := uc.theme.BuildNavbar(themeReq)

	// ── Assemble UI tree ─────────────────────────────────────────────────
	sections := []models.UIComponent{}

	if len(res.trending) > 0 {
		sections = append(sections, buildHeroBanner(res.trending[0], heroVariant))
	}
	if len(res.continueWatch) > 0 {
		sections = append(sections, buildContinueWatchingSection(res.continueWatch))
	}
	if len(res.trending) > 0 {
		sections = append(sections, buildTrendingSection(res.trending))
	}
	for _, row := range res.recRows {
		sections = append(sections, buildRecommendationSection(row))
	}
	if userTier == models.TierFree {
		sections = append(sections, buildUpsellBanner())
	}

	return &models.ScreenResponseV2{
		SchemaVersion: schemaVersion,
		RequestID:     generateRequestID(),
		ScreenID:      "home",
		TTLSeconds:    300,
		Metadata: models.ScreenMetadata{
			UserID:       req.UserID,
			ABExperiment: heroVariant,
			GeneratedAt:  time.Now().UTC().Format(time.RFC3339),
			CacheKey:     fmt.Sprintf("home:%s:%s:%s", req.UserID, heroVariant, designSystem.Version),
		},
		DesignSystem: designSystem,
		Navbar:       navbar,
		Screen: models.UIComponent{
			Type:     "container",
			ID:       "home_screen",
			Version:  1,
			Props:    map[string]interface{}{"scroll_direction": "vertical"},
			Children: sections,
		},
	}, nil
}

var _ = json.Marshal // keep import
