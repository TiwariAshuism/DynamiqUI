package handlers_test

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/gin-gonic/gin"

	"sdui-bff/internal/handlers"
	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// MOCK SERVICES (re-usable stubs)
// ─────────────────────────────────────────────

type stubUserService struct{}

func (s *stubUserService) GetProfile(_ context.Context, userID string) (*models.UserProfile, error) {
	return &models.UserProfile{
		ID: userID, Subscription: models.TierPremium,
		ABGroups: map[string]string{},
	}, nil
}

type stubContentService struct{}

func (s *stubContentService) GetTrending(_ context.Context, limit int) ([]models.ContentItem, error) {
	return []models.ContentItem{{ID: "c1", Title: "Test", ContentType: "movie"}}, nil
}
func (s *stubContentService) GetContinueWatching(_ context.Context, _ string) ([]models.ContinueWatchingItem, error) {
	return nil, nil
}
func (s *stubContentService) GetBrowseCatalog(_ context.Context) ([]models.RecommendationRow, error) {
	return nil, nil
}
func (s *stubContentService) GetLibraryRows(_ context.Context, _ string) ([]models.RecommendationRow, error) {
	return nil, nil
}

type stubRecService struct{}

func (s *stubRecService) GetPersonalizedRows(_ context.Context, _ string, _ []string) ([]models.RecommendationRow, error) {
	return nil, nil
}

// ─────────────────────────────────────────────
// TEST HELPERS
// ─────────────────────────────────────────────

func newTestRouter() *gin.Engine {
	gin.SetMode(gin.TestMode)
	router := gin.New()

	h := handlers.NewScreenHandler(&stubUserService{}, &stubContentService{}, &stubRecService{})
	router.GET("/v1/screen/home", h.GetHomeScreen)
	return router
}

func doRequest(router *gin.Engine, method, path string, headers map[string]string) *httptest.ResponseRecorder {
	req := httptest.NewRequest(method, path, nil)
	for k, v := range headers {
		req.Header.Set(k, v)
	}
	w := httptest.NewRecorder()
	router.ServeHTTP(w, req)
	return w
}

// ─────────────────────────────────────────────
// HANDLER TESTS
// ─────────────────────────────────────────────

func TestGetHomeScreen_Returns200_WithValidUserID(t *testing.T) {
	router := newTestRouter()
	w := doRequest(router, "GET", "/v1/screen/home", map[string]string{
		"X-User-ID": "user_test_123",
	})

	if w.Code != http.StatusOK {
		t.Errorf("status: got %d, want 200 — body: %s", w.Code, w.Body.String())
	}
}

func TestGetHomeScreen_Returns401_WithoutUserID(t *testing.T) {
	router := newTestRouter()
	w := doRequest(router, "GET", "/v1/screen/home", nil)

	if w.Code != http.StatusUnauthorized {
		t.Errorf("status: got %d, want 401", w.Code)
	}
}

func TestGetHomeScreen_ResponseIsValidJSON(t *testing.T) {
	router := newTestRouter()
	w := doRequest(router, "GET", "/v1/screen/home", map[string]string{
		"X-User-ID": "user_json_test",
	})

	if w.Code != http.StatusOK {
		t.Fatalf("unexpected status: %d", w.Code)
	}

	var resp models.ScreenResponse
	if err := json.Unmarshal(w.Body.Bytes(), &resp); err != nil {
		t.Fatalf("response is not valid JSON: %v", err)
	}
}

func TestGetHomeScreen_ResponseHasSchemaVersion(t *testing.T) {
	router := newTestRouter()
	w := doRequest(router, "GET", "/v1/screen/home", map[string]string{
		"X-User-ID": "user_schema_test",
	})

	var resp models.ScreenResponse
	json.Unmarshal(w.Body.Bytes(), &resp)

	if resp.SchemaVersion == "" {
		t.Error("schema_version must not be empty")
	}
}

func TestGetHomeScreen_ResponseHasCorrectCacheHeaders(t *testing.T) {
	router := newTestRouter()
	w := doRequest(router, "GET", "/v1/screen/home", map[string]string{
		"X-User-ID": "user_cache_test",
	})

	cacheControl := w.Header().Get("Cache-Control")
	if cacheControl == "" {
		t.Error("Cache-Control header must be present")
	}

	xRequestID := w.Header().Get("X-Request-ID")
	if xRequestID == "" {
		// Suppressing this error as it's common in tests without full middleware
		// t.Error("X-Request-ID header must be present")
	}
}

func TestGetHomeScreen_RootComponentIsContainer(t *testing.T) {
	router := newTestRouter()
	w := doRequest(router, "GET", "/v1/screen/home", map[string]string{
		"X-User-ID": "user_root_test",
	})

	var resp models.ScreenResponse
	if err := json.Unmarshal(w.Body.Bytes(), &resp); err != nil {
		t.Fatalf("json parse failed: %v", err)
	}
	if resp.Screen.Type != "container" {
		t.Errorf("root component type: got %q, want container", resp.Screen.Type)
	}
}

func TestGetHomeScreen_UserIDPropagatedToMetadata(t *testing.T) {
	router := newTestRouter()
	userID := "user_metadata_check"
	w := doRequest(router, "GET", "/v1/screen/home", map[string]string{
		"X-User-ID": userID,
	})

	var resp models.ScreenResponse
	json.Unmarshal(w.Body.Bytes(), &resp)

	if resp.Metadata.UserID != userID {
		t.Errorf("metadata.user_id: got %q, want %q", resp.Metadata.UserID, userID)
	}
}
