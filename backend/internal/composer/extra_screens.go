package composer

import (
	"context"
	"fmt"
	"time"

	"sdui-bff/internal/models"
	"sdui-bff/internal/services"
)

// ExtraScreensComposer builds browse / library / profile SDUI screens.
type ExtraScreensComposer struct {
	userSvc    services.UserService
	contentSvc services.ContentService
}

func NewExtraScreensComposer(
	u services.UserService,
	c services.ContentService,
) *ExtraScreensComposer {
	return &ExtraScreensComposer{userSvc: u, contentSvc: c}
}

// ComposeBrowseScreen returns a dense grid + many carousels for exploration.
func (e *ExtraScreensComposer) ComposeBrowseScreen(
	ctx context.Context,
	req ScreenRequest,
) (*models.ScreenResponse, error) {
	rows, err := e.contentSvc.GetBrowseCatalog(ctx)
	if err != nil {
		return nil, err
	}

	sections := []models.UIComponent{
		buildBrowseHeader(),
		buildQuickNavRow(),
	}

	for _, row := range rows {
		sections = append(sections, buildRecommendationSection(row))
	}

	return &models.ScreenResponse{
		SchemaVersion: schemaVersion,
		RequestID:     generateRequestID(),
		ScreenID:      "browse",
		TTLSeconds:    600,
		Metadata: models.ScreenMetadata{
			UserID:      req.UserID,
			GeneratedAt: time.Now().UTC().Format(time.RFC3339),
			CacheKey:    fmt.Sprintf("browse:%s", req.UserID),
		},
		Screen: models.UIComponent{
			Type:    "container",
			ID:      "browse_screen",
			Version: 1,
			Props: map[string]interface{}{
				"scroll_direction": "vertical",
			},
			Children: sections,
		},
	}, nil
}

// ComposeLibraryScreen surfaces watchlist, downloads, and history.
func (e *ExtraScreensComposer) ComposeLibraryScreen(
	ctx context.Context,
	req ScreenRequest,
) (*models.ScreenResponse, error) {
	rows, err := e.contentSvc.GetLibraryRows(ctx, req.UserID)
	if err != nil {
		return nil, err
	}

	sections := []models.UIComponent{
		textComponent("library_title", "Your Library", "heading1"),
		textComponent("library_subtitle", "Watchlist, downloads, and history", "caption"),
	}

	for _, row := range rows {
		sections = append(sections, buildRecommendationSection(row))
	}

	return &models.ScreenResponse{
		SchemaVersion: schemaVersion,
		RequestID:     generateRequestID(),
		ScreenID:      "library",
		TTLSeconds:    300,
		Metadata: models.ScreenMetadata{
			UserID:      req.UserID,
			GeneratedAt: time.Now().UTC().Format(time.RFC3339),
			CacheKey:    fmt.Sprintf("library:%s", req.UserID),
		},
		Screen: models.UIComponent{
			Type:    "container",
			ID:      "library_screen",
			Version: 1,
			Props: map[string]interface{}{
				"scroll_direction": "vertical",
			},
			Children: sections,
		},
	}, nil
}

// ComposeProfileScreen shows account summary and navigation to subscription.
func (e *ExtraScreensComposer) ComposeProfileScreen(
	ctx context.Context,
	req ScreenRequest,
) (*models.ScreenResponse, error) {
	user, err := e.userSvc.GetProfile(ctx, req.UserID)
	if err != nil {
		return nil, err
	}

	stats := []models.UIComponent{
		textComponent("stat_hours", "1,240 hours watched", "body"),
		textComponent("stat_titles", "312 titles in My List", "body"),
		textComponent("stat_devices", "4 devices linked", "body"),
	}

	children := []models.UIComponent{
		buildProfileHeader(user),
		sectionComponent("section_stats", "Your stats", stats, nil, "vertical_list"),
		buttonComponent("profile_subscription", "Manage subscription", "secondary",
			navigateAction("/subscription/upgrade")),
		buttonComponent("profile_help", "Help & support", "ghost",
			navigateAction("/help")),
		buttonComponent("profile_browse", "Browse catalog", "primary",
			navigateAction("/browse")),
	}

	return &models.ScreenResponse{
		SchemaVersion: schemaVersion,
		RequestID:     generateRequestID(),
		ScreenID:      "profile",
		TTLSeconds:    900,
		Metadata: models.ScreenMetadata{
			UserID:      req.UserID,
			GeneratedAt: time.Now().UTC().Format(time.RFC3339),
			CacheKey:    fmt.Sprintf("profile:%s", req.UserID),
		},
		Screen: models.UIComponent{
			Type:     "container",
			ID:       "profile_screen",
			Version:  1,
			Children: children,
		},
	}, nil
}

func buildBrowseHeader() models.UIComponent {
	return models.UIComponent{
		Type:    "container",
		ID:      "browse_header",
		Version: 1,
		Style: &models.StyleProps{
			PaddingStart: 16, PaddingEnd: 16, PaddingTop: 8, PaddingBottom: 8,
		},
		Children: []models.UIComponent{
			textComponent("browse_h1", "Browse", "heading1"),
			textComponent("browse_sub", "Thousands of titles — updated daily", "caption"),
		},
	}
}

func buildQuickNavRow() models.UIComponent {
	chips := []models.UIComponent{
		buttonComponent("nav_home", "Home", "secondary", navigateAction("/home")),
		buttonComponent("nav_library", "Library", "secondary", navigateAction("/library")),
		buttonComponent("nav_profile", "Profile", "secondary", navigateAction("/profile")),
	}
	return models.UIComponent{
		Type:    "horizontal_carousel",
		ID:      "browse_quick_nav",
		Version: 1,
		Props: map[string]interface{}{
			"paginated":          false,
			"item_spacing_dp":    8,
			"content_padding_dp": 16,
		},
		Children: chips,
	}
}

func buildProfileHeader(user *models.UserProfile) models.UIComponent {
	return models.UIComponent{
		Type:    "container",
		ID:      "profile_header",
		Version: 1,
		Style: &models.StyleProps{
			PaddingStart: 16, PaddingEnd: 16, PaddingTop: 16, PaddingBottom: 24,
		},
		Children: []models.UIComponent{
			{
				Type:    "image",
				ID:      "profile_avatar",
				Version: 1,
				Props: map[string]interface{}{
					"url":            user.AvatarURL,
					"content_desc":   "Profile avatar",
					"aspect_ratio":   1.0,
					"fade_in":        false,
				},
				Style: &models.StyleProps{Width: "96dp", Height: "96dp"},
			},
			textComponent("profile_name", user.DisplayName, "heading2"),
			textComponent("profile_tier", "Plan: "+string(user.Subscription), "caption"),
		},
	}
}
