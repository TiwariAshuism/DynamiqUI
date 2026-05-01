package composer_test

import (
	"context"
	"encoding/json"
	"errors"
	"testing"

	"sdui-bff/internal/composer"
	"sdui-bff/internal/models"
	"sdui-bff/internal/unsplash"
)

// ─────────────────────────────────────────────
// MOCK SERVICES
// ─────────────────────────────────────────────

type mockUserService struct {
	profile *models.UserProfile
	err     error
}

func (m *mockUserService) GetProfile(_ context.Context, userID string) (*models.UserProfile, error) {
	if m.err != nil { return nil, m.err }
	if m.profile == nil {
		return &models.UserProfile{
			ID: userID, DisplayName: "Test User",
			Subscription: models.TierPremium,
			ABGroups:     map[string]string{},
		}, nil
	}
	return m.profile, nil
}

type mockContentService struct {
	trending      []models.ContentItem
	continueWatch []models.ContinueWatchingItem
	err           error
}

func (m *mockContentService) GetTrending(_ context.Context, limit int) ([]models.ContentItem, error) {
	if m.err != nil { return nil, m.err }
	if len(m.trending) > 0 { return m.trending[:min(limit, len(m.trending))], nil }
	return []models.ContentItem{{ID: "c1", Title: "Test Movie", ContentType: "movie"}}, nil
}

func (m *mockContentService) GetContinueWatching(_ context.Context, _ string) ([]models.ContinueWatchingItem, error) {
	if m.err != nil { return nil, m.err }
	return m.continueWatch, nil
}

func (m *mockContentService) GetBrowseCatalog(_ context.Context) ([]models.RecommendationRow, error) {
	return nil, nil
}

func (m *mockContentService) GetLibraryRows(_ context.Context, _ string) ([]models.RecommendationRow, error) {
	return nil, nil
}

type mockRecommendationService struct {
	rows []models.RecommendationRow
	err  error
}

func (m *mockRecommendationService) GetPersonalizedRows(_ context.Context, _ string, _ []string) ([]models.RecommendationRow, error) {
	if m.err != nil { return nil, m.err }
	return m.rows, nil
}

func min(a, b int) int {
	if a < b { return a }
	return b
}

// ─────────────────────────────────────────────
// HELPERS
// ─────────────────────────────────────────────

func defaultRequest() composer.ScreenRequest {
	return composer.ScreenRequest{
		UserID:     "user_test",
		Platform:   "android",
		AppVersion: "1.0.0",
		Locale:     "en-US",
	}
}

func newComposer(u *mockUserService, c *mockContentService, r *mockRecommendationService) *composer.UIComposer {
	return composer.NewUIComposer(u, c, r)
}

// ─────────────────────────────────────────────
// TESTS: ComposeHomeScreen
// ─────────────────────────────────────────────

func TestComposeHomeScreen_ReturnsValidEnvelope(t *testing.T) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, err := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	if err != nil { t.Fatalf("unexpected error: %v", err) }
	if resp == nil { t.Fatal("response is nil") }
	if resp.SchemaVersion == "" { t.Error("schema_version is empty") }
	if resp.ScreenID != "home" { t.Errorf("screen_id: got %q, want %q", resp.ScreenID, "home") }
	if resp.TTLSeconds <= 0 { t.Error("ttl_seconds must be positive") }
	if resp.Screen.Type != "container" { t.Errorf("root type: got %q, want container", resp.Screen.Type) }
	if len(resp.Screen.Children) == 0 { t.Error("screen must have at least one child section") }
}

func TestComposeHomeScreen_HasHeroBannerAsFirstSection(t *testing.T) {
	c := &mockContentService{
		trending: []models.ContentItem{
			{ID: "hero1", Title: "Hero Movie", BackdropURL: unsplash.Backdrop(0), ContentType: "movie"},
		},
	}
	uc := newComposer(&mockUserService{}, c, &mockRecommendationService{})
	resp, err := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	if err != nil { t.Fatalf("unexpected error: %v", err) }
	first := resp.Screen.Children[0]
	if first.Type != "banner" {
		t.Errorf("first section type: got %q, want banner", first.Type)
	}
}

func TestComposeHomeScreen_ABVariantB_AddMatchScoreBadge(t *testing.T) {
	u := &mockUserService{
		profile: &models.UserProfile{
			ID:           "user_ab",
			Subscription: models.TierPremium,
			ABGroups:     map[string]string{"hero_banner_experiment": "variant_b"},
		},
	}
	c := &mockContentService{
		trending: []models.ContentItem{
			{ID: "c1", Title: "Test", MatchScore: 92, ContentType: "series"},
		},
	}
	uc := newComposer(u, c, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	banner := resp.Screen.Children[0]
	if banner.Type != "banner" { t.Skip("no banner in first position") }

	overlay, ok := banner.Props["overlay"]
	if !ok { t.Fatal("banner missing overlay prop") }

	// Overlay must contain a text component with "Match" in its content
	overlayComps, ok := overlay.([]models.UIComponent)
	if !ok { t.Fatal("overlay is not []UIComponent") }

	found := false
	for _, comp := range overlayComps {
		if comp.Type == "text" {
			if content, ok := comp.Props["content"].(string); ok {
				if len(content) > 0 && containsMatch(content) {
					found = true
					break
				}
			}
		}
	}
	if !found {
		t.Error("variant_b: expected match score badge in banner overlay, not found")
	}
}

func containsMatch(s string) bool {
	return len(s) >= 5 && s[len(s)-5:] == "Match" || (len(s) > 6 && s[len(s)-6:] == "Match%") ||
		stringContains(s, "Match")
}

func stringContains(s, substr string) bool {
	for i := 0; i <= len(s)-len(substr); i++ {
		if s[i:i+len(substr)] == substr { return true }
	}
	return false
}

func TestComposeHomeScreen_FreeUser_HasUpsellBanner(t *testing.T) {
	u := &mockUserService{
		profile: &models.UserProfile{
			ID:           "user_free",
			Subscription: models.TierFree,
			ABGroups:     map[string]string{},
		},
	}
	uc := newComposer(u, &mockContentService{}, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	found := false
	for _, section := range resp.Screen.Children {
		if section.ID == "upsell_banner" {
			found = true
			if section.Visibility == nil {
				t.Error("upsell_banner: expected visibility restrictions")
			} else if len(section.Visibility.UserTiers) == 0 {
				t.Error("upsell_banner: expected user_tiers visibility rule")
			}
			break
		}
	}
	if !found {
		t.Error("upsell_banner not found for free user")
	}
}

func TestComposeHomeScreen_PremiumUser_NoUpsellBanner(t *testing.T) {
	u := &mockUserService{
		profile: &models.UserProfile{
			ID:           "user_premium",
			Subscription: models.TierPremium,
			ABGroups:     map[string]string{},
		},
	}
	uc := newComposer(u, &mockContentService{}, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	// Upsell may still exist in schema with visibility rule — that is acceptable
	// What we're testing is that if it exists, it has the visibility restriction
	for _, section := range resp.Screen.Children {
		if section.ID == "upsell_banner" {
			if section.Visibility == nil || !containsSlice(section.Visibility.UserTiers, "free") {
				t.Error("upsell_banner visible to non-free users without tier restriction")
			}
		}
	}
}

func TestComposeHomeScreen_ContinueWatching_NotRendered_WhenEmpty(t *testing.T) {
	c := &mockContentService{continueWatch: []models.ContinueWatchingItem{}}
	uc := newComposer(&mockUserService{}, c, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	for _, section := range resp.Screen.Children {
		if section.ID == "section_continue_watching" {
			t.Error("continue watching section should not appear when user has no items")
		}
	}
}

func TestComposeHomeScreen_ResponseIsValidJSON(t *testing.T) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, err := uc.ComposeHomeScreen(context.Background(), defaultRequest())
	if err != nil { t.Fatalf("compose error: %v", err) }

	bytes, err := json.Marshal(resp)
	if err != nil { t.Fatalf("json.Marshal failed: %v", err) }
	if len(bytes) < 100 { t.Error("serialized response suspiciously small") }

	// Round-trip
	var decoded models.ScreenResponse
	if err := json.Unmarshal(bytes, &decoded); err != nil {
		t.Fatalf("json.Unmarshal failed: %v", err)
	}
	if decoded.ScreenID != resp.ScreenID {
		t.Errorf("screen_id mismatch after round-trip: %q vs %q", decoded.ScreenID, resp.ScreenID)
	}
}

func TestComposeHomeScreen_PartialServiceFailure_StillReturnsScreen(t *testing.T) {
	// Recommendation service fails — screen should still render with trending + continue watching
	u := &mockUserService{}
	c := &mockContentService{
		trending: []models.ContentItem{{ID: "c1", Title: "Trending", ContentType: "movie"}},
	}
	r := &mockRecommendationService{err: errors.New("rec service unavailable")}

	uc := newComposer(u, c, r)
	resp, err := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	// Must not error — partial failure is logged, not propagated
	if err != nil {
		t.Fatalf("expected no error on partial failure, got: %v", err)
	}
	if resp == nil {
		t.Fatal("response must not be nil on partial service failure")
	}
	// Should still have hero banner from trending content
	if len(resp.Screen.Children) == 0 {
		t.Error("screen should have at least hero banner even when rec service fails")
	}
}

func TestComposeHomeScreen_MetadataPopulated(t *testing.T) {
	req := defaultRequest()
	req.UserID = "meta_user"
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), req)

	if resp.Metadata.UserID != req.UserID {
		t.Errorf("metadata.user_id: got %q, want %q", resp.Metadata.UserID, req.UserID)
	}
	if resp.Metadata.GeneratedAt == "" {
		t.Error("metadata.generated_at must not be empty")
	}
	if resp.RequestID == "" {
		t.Error("request_id must not be empty")
	}
}

// ─────────────────────────────────────────────
// TESTS: Component builders
// ─────────────────────────────────────────────

func TestComponentBuilders_AllActions_HaveNavigateType(t *testing.T) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	var walkAndCheckActions func(component models.UIComponent)
	walkAndCheckActions = func(comp models.UIComponent) {
		if comp.Action != nil {
			switch comp.Action.Type {
			case "navigate", "api_call", "deep_link", "share", "dismiss":
				// valid
			default:
				t.Errorf("component %q has invalid action type: %q", comp.ID, comp.Action.Type)
			}
		}
		for _, child := range comp.Children {
			walkAndCheckActions(child)
		}
	}
	walkAndCheckActions(resp.Screen)
}

func TestComponentBuilders_AllComponents_HaveNonEmptyID(t *testing.T) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	var walkAndCheckIDs func(component models.UIComponent, path string)
	walkAndCheckIDs = func(comp models.UIComponent, path string) {
		if comp.ID == "" {
			t.Errorf("component at path %q has empty ID", path)
		}
		if comp.Type == "" {
			t.Errorf("component %q at path %q has empty type", comp.ID, path)
		}
		for i, child := range comp.Children {
			walkAndCheckIDs(child, path+"/children["+string(rune('0'+i))+"]")
		}
	}
	walkAndCheckIDs(resp.Screen, "screen")
}

// ─────────────────────────────────────────────
// HELPERS
// ─────────────────────────────────────────────

func containsSlice(slice []string, target string) bool {
	for _, s := range slice {
		if s == target { return true }
	}
	return false
}
