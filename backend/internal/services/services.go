package services

import (
	"context"
	"fmt"
	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// USER SERVICE
// ─────────────────────────────────────────────

type UserService interface {
	GetProfile(ctx context.Context, userID string) (*models.UserProfile, error)
}

type userServiceImpl struct{}

func NewUserService() UserService { return &userServiceImpl{} }

func (s *userServiceImpl) GetProfile(_ context.Context, userID string) (*models.UserProfile, error) {
	// In production: HTTP call to user-service with circuit breaker + timeout
	return &models.UserProfile{
		ID:           userID,
		DisplayName:  "Ashu",
		AvatarURL:    "https://cdn.example.com/avatars/" + userID + ".jpg",
		Subscription: models.TierPremium,
		Preferences: models.UserPreferences{
			Language: "en",
			Genres:   []string{"thriller", "sci-fi", "drama"},
			Maturity: "adult",
		},
		ABGroups: map[string]string{
			"hero_banner_experiment": "variant_b",
			"continue_watching_pos":  "top",
		},
	}, nil
}

// ─────────────────────────────────────────────
// CONTENT SERVICE
// ─────────────────────────────────────────────

type ContentService interface {
	GetTrending(ctx context.Context, limit int) ([]models.ContentItem, error)
	GetContinueWatching(ctx context.Context, userID string) ([]models.ContinueWatchingItem, error)
	GetBrowseCatalog(ctx context.Context) ([]models.RecommendationRow, error)
	GetLibraryRows(ctx context.Context, userID string) ([]models.RecommendationRow, error)
}

type contentServiceImpl struct{}

func NewContentService() ContentService { return &contentServiceImpl{} }

func (s *contentServiceImpl) GetTrending(_ context.Context, limit int) ([]models.ContentItem, error) {
	items := make([]models.ContentItem, limit)
	titles := []string{"Dune: Part Three", "Severance S3", "The Penguin S2", "Oppenheimer II",
		"Ripley S2", "The Bear S4", "Shogun S2", "Slow Horses S5", "Succession S5", "Andor S2"}
	for i := 0; i < limit && i < len(titles); i++ {
		items[i] = models.ContentItem{
			ID:           fmt.Sprintf("content_%03d", i+1),
			Title:        titles[i],
			ThumbnailURL: fmt.Sprintf("https://cdn.example.com/thumbnails/%03d.jpg", i+1),
			BackdropURL:  fmt.Sprintf("https://cdn.example.com/backdrops/%03d.jpg", i+1),
			Year:         2024,
			Rating:       "TV-MA",
			ContentType:  "series",
			MatchScore:   95 - i*3,
		}
	}
	return items, nil
}

func (s *contentServiceImpl) GetContinueWatching(_ context.Context, _ string) ([]models.ContinueWatchingItem, error) {
	return []models.ContinueWatchingItem{
		{
			ContentItem: models.ContentItem{
				ID:           "content_021",
				Title:        "Severance",
				ThumbnailURL: "https://cdn.example.com/thumbnails/021.jpg",
				BackdropURL:  "https://cdn.example.com/backdrops/021.jpg",
				ContentType:  "series",
				Rating:       "TV-MA",
			},
			ProgressSeconds:  2640,
			DurationSeconds:  3600,
			LastWatchedAt:    "2024-01-14T22:00:00Z",
			NextEpisodeTitle: "S2E5: The Grim Barbarity...",
		},
		{
			ContentItem: models.ContentItem{
				ID:           "content_055",
				Title:        "Dune: Part Two",
				ThumbnailURL: "https://cdn.example.com/thumbnails/055.jpg",
				BackdropURL:  "https://cdn.example.com/backdrops/055.jpg",
				ContentType:  "movie",
				Rating:       "PG-13",
			},
			ProgressSeconds:  4200,
			DurationSeconds:  9960,
			LastWatchedAt:    "2024-01-13T20:30:00Z",
		},
	}, nil
}

func (s *contentServiceImpl) GetBrowseCatalog(_ context.Context) ([]models.RecommendationRow, error) {
	return []models.RecommendationRow{
		{RowID: "browse_genre", Title: "Browse by genre", Items: mockItems("browse_genre", 12)},
		{RowID: "browse_popular", Title: "Popular this week", Items: mockItems("browse_popular", 10)},
	}, nil
}

func (s *contentServiceImpl) GetLibraryRows(_ context.Context, _ string) ([]models.RecommendationRow, error) {
	return []models.RecommendationRow{
		{RowID: "library_watchlist", Title: "My List", Items: mockItems("watchlist", 6)},
		{RowID: "library_history", Title: "Recently watched", Items: mockItems("history", 8)},
	}, nil
}

// ─────────────────────────────────────────────
// RECOMMENDATION SERVICE
// ─────────────────────────────────────────────

type RecommendationService interface {
	GetPersonalizedRows(ctx context.Context, userID string, genres []string) ([]models.RecommendationRow, error)
}

type recommendationServiceImpl struct{}

func NewRecommendationService() RecommendationService { return &recommendationServiceImpl{} }

func (s *recommendationServiceImpl) GetPersonalizedRows(_ context.Context, _ string, genres []string) ([]models.RecommendationRow, error) {
	// In production: ML recommendation service (collaborative filtering, embeddings)
	rows := []models.RecommendationRow{
		{
			RowID:    "row_recs_scifi",
			Title:    "Top Picks for You",
			Reason:   "Based on your love of sci-fi",
			Strategy: "content_based",
			Items:    mockItems("sci_fi_recs", 8),
		},
		{
			RowID:    "row_recs_new",
			Title:    "New Releases",
			Reason:   "",
			Strategy: "editorial",
			Items:    mockItems("new_releases", 10),
		},
		{
			RowID:    "row_recs_collab",
			Title:    "Viewers Like You Also Watched",
			Reason:   "",
			Strategy: "collaborative",
			Items:    mockItems("collab_recs", 8),
		},
	}
	return rows, nil
}

func mockItems(prefix string, count int) []models.ContentItem {
	items := make([]models.ContentItem, count)
	for i := range items {
		items[i] = models.ContentItem{
			ID:           fmt.Sprintf("%s_%03d", prefix, i+1),
			Title:        fmt.Sprintf("Title %d", i+1),
			ThumbnailURL: fmt.Sprintf("https://cdn.example.com/thumbnails/%s_%03d.jpg", prefix, i+1),
			BackdropURL:  fmt.Sprintf("https://cdn.example.com/backdrops/%s_%03d.jpg", prefix, i+1),
			ContentType:  "series",
			Rating:       "TV-MA",
			MatchScore:   90 - i*5,
		}
	}
	return items
}
