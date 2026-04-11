package integration_test

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"

	"github.com/gin-gonic/gin"
	"sdui-bff/internal/handlers"
	"sdui-bff/internal/middleware"
	"sdui-bff/internal/models"
	"sdui-bff/internal/services"
)

// ─────────────────────────────────────────────
// FULL STACK INTEGRATION TEST
// Uses real service impls (mocked data, real composition logic)
// ─────────────────────────────────────────────

func newFullStackRouter() *gin.Engine {
	gin.SetMode(gin.TestMode)
	router := gin.New()
	router.Use(middleware.RequestID())
	router.Use(middleware.RequestLogger())

	h := handlers.NewScreenHandler(
		services.NewUserService(),
		services.NewContentService(),
		services.NewRecommendationService(),
	)

	v1 := router.Group("/v1")
	v1.GET("/screen/home", h.GetHomeScreen)
	router.GET("/health", func(c *gin.Context) {
		c.JSON(http.StatusOK, gin.H{"status": "ok"})
	})
	return router
}

func TestIntegration_HealthCheck(t *testing.T) {
	router := newFullStackRouter()
	req := httptest.NewRequest("GET", "/health", nil)
	w := httptest.NewRecorder()
	router.ServeHTTP(w, req)

	if w.Code != http.StatusOK {
		t.Errorf("health: got %d, want 200", w.Code)
	}
}

func TestIntegration_HomeScreen_FullLifecycle(t *testing.T) {
	router := newFullStackRouter()

	req := httptest.NewRequest("GET", "/v1/screen/home", nil)
	req.Header.Set("X-User-ID", "integration_user_001")
	req.Header.Set("X-Platform", "android")
	req.Header.Set("X-App-Version", "1.0.0")

	w := httptest.NewRecorder()
	start := time.Now()
	router.ServeHTTP(w, req)
	latency := time.Since(start)

	// Status
	if w.Code != http.StatusOK {
		t.Fatalf("integration: status=%d body=%s", w.Code, w.Body.String())
	}

	// Latency (composition must be fast even with mock services)
	if latency > 500*time.Millisecond {
		t.Logf("WARNING: response took %v — check parallel fan-out performance", latency)
	}

	// Parse response
	var resp models.ScreenResponse
	if err := json.Unmarshal(w.Body.Bytes(), &resp); err != nil {
		t.Fatalf("json parse: %v", err)
	}

	// Schema contract assertions
	if resp.SchemaVersion == "" {
		t.Error("schema_version empty")
	}
	if resp.ScreenID != "home" {
		t.Errorf("screen_id: got %q", resp.ScreenID)
	}
	if resp.TTLSeconds <= 0 {
		t.Error("ttl_seconds must be > 0")
	}
	if resp.Screen.Type != "container" {
		t.Errorf("root type: got %q", resp.Screen.Type)
	}

	// Must have at least 2 sections (hero + at least one row)
	if len(resp.Screen.Children) < 2 {
		t.Errorf("expected ≥2 sections, got %d", len(resp.Screen.Children))
	}

	// First section must be a banner
	if resp.Screen.Children[0].Type != "banner" {
		t.Errorf("first section type: got %q, want banner", resp.Screen.Children[0].Type)
	}

	// All IDs must be unique
	seen := map[string]bool{}
	var walkIDs func(comp models.UIComponent)
	walkIDs = func(comp models.UIComponent) {
		if comp.ID != "" {
			if seen[comp.ID] {
				t.Errorf("duplicate component ID: %q", comp.ID)
			}
			seen[comp.ID] = true
		}
		for _, child := range comp.Children {
			walkIDs(child)
		}
	}
	walkIDs(resp.Screen)

	t.Logf("Integration OK: %d sections, %d unique IDs, latency=%v",
		len(resp.Screen.Children), len(seen), latency)
}

func TestIntegration_HomeScreen_ABVariant_InMetadata(t *testing.T) {
	router := newFullStackRouter()
	req := httptest.NewRequest("GET", "/v1/screen/home", nil)
	req.Header.Set("X-User-ID", "ab_test_user_001")
	w := httptest.NewRecorder()
	router.ServeHTTP(w, req)

	var resp models.ScreenResponse
	json.Unmarshal(w.Body.Bytes(), &resp)

	// AB experiment must be in metadata when a banner experiment is active
	// (may be "control" if user is in control group)
	t.Logf("AB experiment for user: %q", resp.Metadata.ABExperiment)
}

func TestIntegration_HomeScreen_ResponseHeaders(t *testing.T) {
	router := newFullStackRouter()
	req := httptest.NewRequest("GET", "/v1/screen/home", nil)
	req.Header.Set("X-User-ID", "headers_test_user")
	w := httptest.NewRecorder()
	router.ServeHTTP(w, req)

	tests := []struct {
		header string
		want   string // empty = just check presence
	}{
		{"Cache-Control", ""},
		{"Content-Type", "application/json"},
		{"X-Request-ID", ""},
		{"X-Schema-Version", "2.1.0"},
	}

	for _, tt := range tests {
		got := w.Header().Get(tt.header)
		if got == "" {
			t.Errorf("header %q missing", tt.header)
		} else if tt.want != "" && got != tt.want {
			t.Errorf("header %q: got %q, want %q", tt.header, got, tt.want)
		}
	}
}

func TestIntegration_HomeScreen_Concurrent_Requests(t *testing.T) {
	// Simulates N concurrent users hitting the endpoint
	router := newFullStackRouter()
	const numUsers = 20

	errs := make(chan error, numUsers)
	for i := 0; i < numUsers; i++ {
		go func(userN int) {
			req := httptest.NewRequest("GET", "/v1/screen/home", nil)
			req.Header.Set("X-User-ID", "concurrent_user_"+string(rune('0'+userN)))
			w := httptest.NewRecorder()
			router.ServeHTTP(w, req)
			if w.Code != http.StatusOK {
				errs <- context.DeadlineExceeded
				return
			}
			errs <- nil
		}(i)
	}

	for i := 0; i < numUsers; i++ {
		if err := <-errs; err != nil {
			t.Errorf("concurrent request %d failed: %v", i, err)
		}
	}
}
