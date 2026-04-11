package composer

import (
	"context"
	"encoding/json"
	"fmt"
	"sync"
	"time"

	"sdui-bff/internal/models"
	"sdui-bff/internal/services"
)

// ─────────────────────────────────────────────
// DETAIL SCREEN COMPOSER
// ─────────────────────────────────────────────
//
// The detail screen is also fully server-driven.
// Layout: hero banner → metadata row → description → cast → similar content
//
// This demonstrates that SDUI isn't just for home screens — any screen
// with dynamic, personalized content benefits from the pattern.

type DetailComposer struct {
	contentSvc services.ContentService
	recSvc     services.RecommendationService
}

func NewDetailComposer(c services.ContentService, r services.RecommendationService) *DetailComposer {
	return &DetailComposer{contentSvc: c, recSvc: r}
}

type DetailRequest struct {
	ContentID  string
	UserID     string
	Platform   string
	AppVersion string
}

func (dc *DetailComposer) ComposeDetailScreen(ctx context.Context, req DetailRequest) (*models.ScreenResponse, error) {
	// Parallel fetch: content detail + similar items
	var (
		wg      sync.WaitGroup
		mu      sync.Mutex
		content *models.ContentItem
		similar []models.ContentItem
		fetchErr error
	)

	wg.Add(2)
	go func() {
		defer wg.Done()
		// In production: ContentService.GetByID(ctx, req.ContentID)
		items, err := dc.contentSvc.GetTrending(ctx, 1)
		mu.Lock()
		defer mu.Unlock()
		if err != nil {
			fetchErr = err
			return
		}
		if len(items) > 0 {
			c := items[0]
			c.ID = req.ContentID
			c.Title = "Dune: Part Three" // stub — real impl fetches by ID
			content = &c
		}
	}()

	go func() {
		defer wg.Done()
		items, err := dc.contentSvc.GetTrending(ctx, 8)
		mu.Lock()
		defer mu.Unlock()
		if err != nil {
			return // non-fatal
		}
		similar = items
	}()

	wg.Wait()

	if fetchErr != nil || content == nil {
		return nil, fmt.Errorf("content fetch failed: %w", fetchErr)
	}

	// Build the UI tree
	sections := []models.UIComponent{
		buildDetailHero(*content),
		buildMetadataRow(*content),
		buildDescriptionSection(*content),
		buildActionRow(*content, req.UserID),
	}

	if len(similar) > 0 {
		sections = append(sections, buildSimilarSection(similar))
	}

	return &models.ScreenResponse{
		SchemaVersion: schemaVersion,
		RequestID:     generateRequestID(),
		ScreenID:      "detail",
		TTLSeconds:    600, // detail pages cache longer than home
		Metadata: models.ScreenMetadata{
			UserID:      req.UserID,
			GeneratedAt: nowUTC(),
			CacheKey:    fmt.Sprintf("detail:%s:%s", req.ContentID, req.UserID),
		},
		Screen: models.UIComponent{
			Type:     "container",
			ID:       "detail_screen_" + req.ContentID,
			Version:  1,
			Props:    map[string]interface{}{"scroll_direction": "vertical"},
			Children: sections,
		},
	}, nil
}

// ─────────────────────────────────────────────
// DETAIL COMPONENT BUILDERS
// ─────────────────────────────────────────────

func buildDetailHero(item models.ContentItem) models.UIComponent {
	return models.UIComponent{
		Type:    "banner",
		ID:      "detail_hero_" + item.ID,
		Version: 1,
		Style:   &models.StyleProps{Height: "300dp"},
		Props: map[string]interface{}{
			"background_url": item.BackdropURL,
			"content_desc":   item.Title + " backdrop",
			"gradient_type":  "bottom_fade",
			"overlay": []models.UIComponent{
				textComponent("detail_title_"+item.ID, item.Title, "heading1"),
				textComponent("detail_meta_"+item.ID,
					fmt.Sprintf("%d • %s • %s", item.Year, item.Rating, item.ContentType),
					"caption"),
			},
		},
		Analytics: &models.Analytics{
			ComponentName: "detail_hero",
			ContentID:     item.ID,
			SectionIndex:  0,
		},
	}
}

func buildMetadataRow(item models.ContentItem) models.UIComponent {
	// Score badge + genre chips in a horizontal row
	children := []models.UIComponent{
		{
			Type:    "text",
			ID:      "detail_score_" + item.ID,
			Version: 1,
			Props: map[string]interface{}{
				"content":    fmt.Sprintf("%d%% Match", item.MatchScore),
				"text_style": "label",
				"color":      "#46d369", // Netflix green for high match
			},
		},
	}

	for i, genre := range item.Genres {
		children = append(children, models.UIComponent{
			Type:    "text",
			ID:      fmt.Sprintf("genre_chip_%s_%d", item.ID, i),
			Version: 1,
			Props: map[string]interface{}{
				"content":    genre,
				"text_style": "caption",
			},
		})
	}

	return models.UIComponent{
		Type:    "horizontal_carousel",
		ID:      "detail_metadata_row_" + item.ID,
		Version: 1,
		Props: map[string]interface{}{
			"paginated":          false,
			"item_spacing_dp":    12,
			"content_padding_dp": 16,
		},
		Children: children,
	}
}

func buildDescriptionSection(item models.ContentItem) models.UIComponent {
	desc := item.Description
	if desc == "" {
		desc = "An immersive journey into a world unlike any other. Follow the story of " + item.Title + " as it unfolds across " + fmt.Sprintf("%d minutes", item.DurationMins) + " of breathtaking storytelling."
	}

	return models.UIComponent{
		Type:    "container",
		ID:      "detail_desc_" + item.ID,
		Version: 1,
		Style: &models.StyleProps{
			PaddingStart: 16, PaddingEnd: 16,
			PaddingTop: 12, PaddingBottom: 12,
		},
		Children: []models.UIComponent{
			textComponent("desc_text_"+item.ID, desc, "body"),
		},
	}
}

func buildActionRow(item models.ContentItem, userID string) models.UIComponent {
	playPayload, _ := json.Marshal(models.NavigatePayload{
		Route: "/player/" + item.ID, Transition: models.NavTransitionNone,
	})
	downloadPayload, _ := json.Marshal(models.APICallPayload{
		Method: "POST",
		URL:    fmt.Sprintf("/v1/downloads/%s", item.ID),
	})
	watchlistPayload, _ := json.Marshal(models.APICallPayload{
		Method: "POST",
		URL:    "/v1/watchlist",
		Body:   map[string]interface{}{"content_id": item.ID, "user_id": userID},
	})

	return models.UIComponent{
		Type:    "container",
		ID:      "detail_actions_" + item.ID,
		Version: 1,
		Style: &models.StyleProps{
			PaddingStart: 16, PaddingEnd: 16, PaddingBottom: 16,
		},
		Children: []models.UIComponent{
			buttonComponent("btn_play_"+item.ID, "▶  Play", "primary",
				&models.UIAction{Type: "navigate", Payload: playPayload}),
			buttonComponent("btn_download_"+item.ID, "⬇  Download", "secondary",
				&models.UIAction{Type: "api_call", Payload: downloadPayload}),
			buttonComponent("btn_watchlist_"+item.ID, "+ My List", "ghost",
				&models.UIAction{Type: "api_call", Payload: watchlistPayload}),
			buttonComponent("btn_share_"+item.ID, "Share", "text",
				&models.UIAction{
					Type: "share",
					Payload: marshalPayload(map[string]string{
						"title": item.Title,
						"url":   fmt.Sprintf("https://watch.example.com/detail/%s", item.ID),
					}),
				}),
		},
	}
}

func buildSimilarSection(items []models.ContentItem) models.UIComponent {
	cards := make([]models.UIComponent, len(items))
	for i, item := range items {
		cards[i] = contentCard("similar_card_"+item.ID, item, "portrait", i, 4)
	}
	return sectionComponent("section_similar", "More Like This", cards, nil, "horizontal_carousel")
}

// ─────────────────────────────────────────────
// HELPERS
// ─────────────────────────────────────────────

func nowUTC() string {
	return time.Now().UTC().Format(time.RFC3339)
}
