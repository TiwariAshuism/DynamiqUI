package composer_test

import (
	"context"
	"encoding/json"
	"flag"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// SCHEMA SNAPSHOT TESTS
// ─────────────────────────────────────────────
//
// Snapshot tests capture the exact JSON output of ComposeHomeScreen and compare
// it against a stored "golden file". If the output changes unexpectedly, the
// test fails — you must explicitly update the snapshot to accept the change.
//
// This is invaluable for catching accidental schema changes that would break
// Android clients. A refactor that renames a prop key from "text_style" to
// "textStyle" would silently pass unit tests but fail snapshot tests.
//
// Usage:
//   Run tests normally:       go test ./composer/... -run TestSnapshot
//   Update golden files:      go test ./composer/... -run TestSnapshot -update-snapshots
//   See diff on failure:      go test ./composer/... -run TestSnapshot -v

var updateSnapshots = flag.Bool("update-snapshots", false, "overwrite golden snapshot files")

func TestSnapshot_HomeScreen_DefaultUser(t *testing.T) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, err := uc.ComposeHomeScreen(context.Background(), defaultRequest())
	if err != nil {
		t.Fatalf("compose failed: %v", err)
	}

	// Normalize: zero out non-deterministic fields before snapshotting
	normalizeResponse(resp)

	assertMatchesSnapshot(t, "home_screen_default", resp)
}

func TestSnapshot_HomeScreen_ABVariantB(t *testing.T) {
	u := &mockUserService{
		profile: &models.UserProfile{
			ID: "snap_user", Subscription: models.TierPremium,
			ABGroups: map[string]string{"hero_banner_experiment": "variant_b"},
		},
	}
	uc := newComposer(u, &mockContentService{}, &mockRecommendationService{})
	resp, err := uc.ComposeHomeScreen(context.Background(), defaultRequest())
	if err != nil {
		t.Fatalf("compose failed: %v", err)
	}
	normalizeResponse(resp)
	assertMatchesSnapshot(t, "home_screen_variant_b", resp)
}

func TestSnapshot_HomeScreen_FreeUser(t *testing.T) {
	u := &mockUserService{
		profile: &models.UserProfile{
			ID: "free_snap_user", Subscription: models.TierFree,
			ABGroups: map[string]string{},
		},
	}
	uc := newComposer(u, &mockContentService{}, &mockRecommendationService{})
	resp, err := uc.ComposeHomeScreen(context.Background(), defaultRequest())
	if err != nil {
		t.Fatalf("compose failed: %v", err)
	}
	normalizeResponse(resp)
	assertMatchesSnapshot(t, "home_screen_free_user", resp)
}

func TestSnapshot_ComponentTypes_NotRemoved(t *testing.T) {
	// This test ensures that no component type that existed in the previous
	// snapshot has been accidentally removed. Removal = breaking change.
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	foundTypes := collectTypes(resp.Screen)

	// These types must always be present in a default home screen response
	requiredTypes := []string{"container", "section", "text", "banner", "button", "card", "horizontal_carousel"}
	for _, required := range requiredTypes {
		if _, ok := foundTypes[required]; !ok {
			t.Errorf("required component type %q is missing from the home screen response", required)
		}
	}
}

func TestSnapshot_SchemaVersion_Matches(t *testing.T) {
	uc := newComposer(&mockUserService{}, &mockContentService{}, &mockRecommendationService{})
	resp, _ := uc.ComposeHomeScreen(context.Background(), defaultRequest())

	const expectedVersion = "2.1.0"
	if resp.SchemaVersion != expectedVersion {
		t.Errorf("schema_version: got %q, want %q", resp.SchemaVersion, expectedVersion)
	}
}

// ─────────────────────────────────────────────
// SNAPSHOT HELPERS
// ─────────────────────────────────────────────

func assertMatchesSnapshot(t *testing.T, name string, resp *models.ScreenResponse) {
	t.Helper()

	actual, err := json.MarshalIndent(resp, "", "  ")
	if err != nil {
		t.Fatalf("marshal: %v", err)
	}

	snapshotPath := filepath.Join("testdata", "snapshots", name+".json")

	if *updateSnapshots {
		// Write the current output as the new golden file
		if err := os.MkdirAll(filepath.Dir(snapshotPath), 0755); err != nil {
			t.Fatalf("mkdir: %v", err)
		}
		if err := os.WriteFile(snapshotPath, actual, 0644); err != nil {
			t.Fatalf("write snapshot: %v", err)
		}
		t.Logf("Snapshot updated: %s", snapshotPath)
		return
	}

	// Read existing golden file
	golden, err := os.ReadFile(snapshotPath)
	if os.IsNotExist(err) {
		t.Errorf("Snapshot file does not exist: %s\nRun with -update-snapshots to create it", snapshotPath)
		return
	}
	if err != nil {
		t.Fatalf("read snapshot: %v", err)
	}

	// Compare
	if string(actual) != string(golden) {
		diff := computeDiff(string(golden), string(actual))
		t.Errorf("Snapshot mismatch for %q.\n\nTo update: go test ./composer/... -run TestSnapshot -update-snapshots\n\nDiff (- golden, + actual):\n%s",
			name, diff)
	}
}

// normalizeResponse zeros out non-deterministic fields so snapshots are stable.
func normalizeResponse(resp *models.ScreenResponse) {
	resp.RequestID = "req_SNAPSHOT"
	resp.Metadata.GeneratedAt = "2024-01-01T00:00:00Z"
	resp.Metadata.CacheKey = "home:SNAPSHOT:control"
	// Normalize any timestamp-containing IDs in the tree
	normalizeComponentIDs(&resp.Screen)
}

func normalizeComponentIDs(comp *models.UIComponent) {
	// IDs that embed timestamps are non-deterministic — normalize them
	// In practice, our component IDs are stable (content_id-based), so this is mostly a no-op
	for i := range comp.Children {
		normalizeComponentIDs(&comp.Children[i])
	}
}

// collectTypes returns all component types used in a tree.
func collectTypes(root models.UIComponent) map[string]int {
	counts := map[string]int{}
	var walk func(models.UIComponent)
	walk = func(c models.UIComponent) {
		if c.Type == "" {
			return
		}
		counts[c.Type]++
		for _, child := range c.Children {
			walk(child)
		}
		// Also look into props for nested components (e.g. banner overlay)
		for _, v := range c.Props {
			if comp, ok := v.(models.UIComponent); ok {
				walk(comp)
			} else if comps, ok := v.([]models.UIComponent); ok {
				for _, comp := range comps {
					walk(comp)
				}
			}
		}
	}
	walk(root)
	return counts
}

// computeDiff returns a simple line-level diff (no external dependency).
func computeDiff(golden, actual string) string {
	goldenLines := strings.Split(golden, "\n")
	actualLines := strings.Split(actual, "\n")

	var sb strings.Builder
	maxLines := len(goldenLines)
	if len(actualLines) > maxLines {
		maxLines = len(actualLines)
	}

	diffCount := 0
	for i := 0; i < maxLines && diffCount < 30; i++ {
		g := ""
		a := ""
		if i < len(goldenLines) {
			g = goldenLines[i]
		}
		if i < len(actualLines) {
			a = actualLines[i]
		}
		if g != a {
			if g != "" {
				sb.WriteString(fmt.Sprintf("- [line %d] %s\n", i+1, g))
			}
			if a != "" {
				sb.WriteString(fmt.Sprintf("+ [line %d] %s\n", i+1, a))
			}
			diffCount++
		}
	}
	if diffCount >= 30 {
		sb.WriteString("... (truncated — run with -v for full diff)\n")
	}
	return sb.String()
}

