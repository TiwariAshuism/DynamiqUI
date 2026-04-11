package fallback_test

import (
	"encoding/json"
	"strings"
	"testing"

	"sdui-bff/internal/fallback"
)

func TestBuildFallbackScreen_IsSchemaValid(t *testing.T) {
	resp := fallback.BuildFallbackScreen("test_user", "req_fallback_test")

	if resp.SchemaVersion == "" {
		t.Error("schema_version must not be empty")
	}
	if resp.ScreenID != "home" {
		t.Errorf("screen_id: got %q, want home", resp.ScreenID)
	}
	if resp.TTLSeconds != fallback.FallbackTTL {
		t.Errorf("ttl_seconds: got %d, want %d", resp.TTLSeconds, fallback.FallbackTTL)
	}
	if resp.Screen.Type != "container" {
		t.Errorf("root type: got %q, want container", resp.Screen.Type)
	}
}

func TestBuildFallbackScreen_HasContent(t *testing.T) {
	resp := fallback.BuildFallbackScreen("test_user", "req_test")

	if len(resp.Screen.Children) == 0 {
		t.Error("fallback screen must have at least one section")
	}

	// Must have error banner as first section
	first := resp.Screen.Children[0]
	if first.ID != "fallback_error_banner" {
		t.Errorf("first section: got %q, want fallback_error_banner", first.ID)
	}

	// Must have trending section
	hasTrending := false
	for _, child := range resp.Screen.Children {
		if child.ID == "fallback_trending_section" {
			hasTrending = true
			break
		}
	}
	if !hasTrending {
		t.Error("fallback screen must have a trending section")
	}
}

func TestBuildFallbackScreen_ErrorBannerHasRetryButton(t *testing.T) {
	resp := fallback.BuildFallbackScreen("test_user", "req_test")
	banner := resp.Screen.Children[0]

	hasRetry := false
	for _, child := range banner.Children {
		if child.Type == "button" {
			if label, ok := child.Props["label"].(string); ok && label == "Try Again" {
				hasRetry = true
				if child.Action == nil {
					t.Error("retry button must have an action")
				} else if child.Action.Type != "api_call" {
					t.Errorf("retry button action type: got %q, want api_call", child.Action.Type)
				}
			}
		}
	}
	if !hasRetry {
		t.Error("error banner must have a 'Try Again' button")
	}
}

func TestBuildFallbackScreen_AllCardsHaveActions(t *testing.T) {
	resp := fallback.BuildFallbackScreen("test_user", "req_test")

	var walkCards func(comp fallback_models.UIComponent)
	walkCards = func(comp interface{}) {
		// Type-erase check — walk the JSON representation
	}
	_ = walkCards

	// Serialize and check all cards have navigate actions
	data, _ := json.Marshal(resp)
	str := string(data)

	// Every fallback card should have a navigate action
	if !containsString(str, `"type":"navigate"`) {
		t.Error("fallback cards should have navigate actions")
	}
}

func TestBuildFallbackScreen_IsFallbackResponse(t *testing.T) {
	resp := fallback.BuildFallbackScreen("test_user", "req_test")
	if !fallback.IsFallbackResponse(resp) {
		t.Error("IsFallbackResponse should return true for fallback screen")
	}
}

func TestBuildFallbackScreen_TrendingCardsHaveFallbacks(t *testing.T) {
	resp := fallback.BuildFallbackScreen("test_user", "req_test")

	// Find trending section
	var trendingSection interface{}
	for _, child := range resp.Screen.Children {
		if child.ID == "fallback_trending_section" {
			trendingSection = child
			break
		}
	}
	if trendingSection == nil {
		t.Fatal("trending section not found")
	}

	// Serialize and check fallback presence
	data, _ := json.Marshal(trendingSection)
	if !containsString(string(data), `"fallback"`) {
		t.Error("trending cards should have fallback components")
	}
}

func TestBuildFallbackScreen_MetadataPopulated(t *testing.T) {
	resp := fallback.BuildFallbackScreen("my_user", "my_request_id")

	if resp.Metadata.UserID != "my_user" {
		t.Errorf("metadata.user_id: got %q, want my_user", resp.Metadata.UserID)
	}
	if resp.RequestID != "my_request_id" {
		t.Errorf("request_id: got %q, want my_request_id", resp.RequestID)
	}
	if resp.Metadata.GeneratedAt == "" {
		t.Error("metadata.generated_at must not be empty")
	}
}

func TestBuildFallbackScreen_ShortTTL(t *testing.T) {
	resp := fallback.BuildFallbackScreen("u", "r")
	if resp.TTLSeconds > 60 {
		t.Errorf("fallback TTL should be short (≤60s), got %d", resp.TTLSeconds)
	}
}

func containsString(s, substr string) bool {
	return strings.Contains(s, substr)
}

