package composer

import (
	"context"
	"fmt"
	"time"

	"sdui-bff/internal/models"
)

// BaseComposer provides common functionality for all composers.
type BaseComposer struct {
	ScreenID string
}

func (b *BaseComposer) StandardEnvelope(req ScreenRequest, screen models.UIComponent, navbar *models.NavbarConfig) *models.ScreenResponseV2 {
	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		RequestID:     fmt.Sprintf("req_%d", time.Now().UnixNano()),
		ScreenID:      b.ScreenID,
		TTLSeconds:    300,
		Metadata: models.ScreenMetadata{
			UserID:      req.UserID,
			GeneratedAt: time.Now().UTC().Format(time.RFC3339),
		},
		DesignSystem: CinemaDesignSystem(),
		Navbar:       navbar,
		Screen:       screen,
	}
}

// ─────────────────────────────────────────────
// CONCRETE COMPOSERS
// ─────────────────────────────────────────────

type HomeComposer struct {
	BaseComposer
}

func (c *HomeComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	screen := models.UIComponent{
		Type:     "container",
		ID:       "cinema_home_screen",
		Props:    map[string]interface{}{"scroll_direction": "vertical"},
		Children: []models.UIComponent{
			buildCinemaHero(),
			buildTrendingNowSection(),
			buildCuratedForYouBento(),
			buildNewReleasesSection(),
		},
	}
	return c.StandardEnvelope(req, screen, CinemaNavbar("/home")), nil
}

type SplashComposer struct { BaseComposer }
func (c *SplashComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	// Re-use existing BuildCinemaSplashScreen logic or similar
	resp := BuildCinemaSplashScreen()
	return resp, nil
}

type LoginComposer struct { BaseComposer }
func (c *LoginComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	resp := BuildCinemaLoginScreen()
	return resp, nil
}

type SearchComposer struct { BaseComposer }
func (c *SearchComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	query := req.Params["q"]
	resp := BuildCinemaSearchScreen(ctx, req.UserID, query)
	return resp, nil
}

type DetailComposerV2 struct { BaseComposer }
func (c *DetailComposerV2) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	contentID := req.Params["contentId"]
	resp, err := BuildCinemaDetailScreen(ctx, req.UserID, contentID)
	return resp, err
}

type LibraryComposer struct { BaseComposer }
func (c *LibraryComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	resp := BuildCinemaLibraryScreen(req.UserID)
	return resp, nil
}

type DownloadsComposer struct { BaseComposer }
func (c *DownloadsComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	// For now, reuse library or build specific downloads view
	resp := BuildCinemaLibraryScreen(req.UserID)
	resp.ScreenID = "downloads"
	// Filter to only show downloads if we had real logic
	return resp, nil
}

type WatchlistComposer struct { BaseComposer }
func (c *WatchlistComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	resp := BuildCinemaLibraryScreen(req.UserID)
	resp.ScreenID = "watchlist"
	return resp, nil
}

type OnboardingComposer struct { BaseComposer }
func (c *OnboardingComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaOnboardingScreen(), nil
}

type SignupComposer struct { BaseComposer }
func (c *SignupComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaSignupScreen(), nil
}

type ForgotPasswordComposer struct { BaseComposer }
func (c *ForgotPasswordComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaForgotPasswordScreen(), nil
}

type HotComposer struct { BaseComposer }
func (c *HotComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaHotScreen(req.UserID), nil
}

type ProfileSelectionComposer struct { BaseComposer }
func (c *ProfileSelectionComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaProfileSelectionScreen(), nil
}

type PlayerComposer struct { BaseComposer }
func (c *PlayerComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	contentID := req.Params["contentId"]
	return BuildCinemaPlayerScreen(contentID), nil
}

type EpisodesComposer struct { BaseComposer }
func (c *EpisodesComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	contentID := req.Params["contentId"]
	return BuildCinemaEpisodesScreen(contentID), nil
}

type TrailerComposer struct { BaseComposer }
func (c *TrailerComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	contentID := req.Params["contentId"]
	return BuildCinemaTrailerScreen(contentID), nil
}

type ProfileComposer struct { BaseComposer }
func (c *ProfileComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaProfileScreen(req.UserID), nil
}

type AccountSettingsComposer struct { BaseComposer }
func (c *AccountSettingsComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaAccountSettingsScreen(), nil
}

type AppSettingsComposer struct { BaseComposer }
func (c *AppSettingsComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaAppSettingsScreen(), nil
}

type SubscriptionComposer struct { BaseComposer }
func (c *SubscriptionComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaSubscriptionScreen(), nil
}

type GenreComposer struct { BaseComposer }
func (c *GenreComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	genre := req.Params["genre"]
	return BuildCinemaGenreScreen(genre), nil
}

type FilterComposer struct { BaseComposer }
func (c *FilterComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaFilterScreen(), nil
}

type ErrorComposer struct { BaseComposer }
func (c *ErrorComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	msg := req.Params["msg"]
	return BuildCinemaErrorScreen(msg), nil
}

type LoadingComposer struct { BaseComposer }
func (c *LoadingComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	return BuildCinemaLoadingScreen(), nil
}

type EmptyComposer struct { BaseComposer }
func (c *EmptyComposer) Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error) {
	title := req.Params["title"]
	msg := req.Params["msg"]
	return BuildCinemaEmptyStateScreen(title, msg), nil
}
