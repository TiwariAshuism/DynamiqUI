// cmd/schema-validator/main.go
// Schema migration and backward compatibility validator.
//
// Usage:
//   go run ./cmd/schema-validator/main.go --base v1_schema.json --new v2_schema.json
//   go run ./cmd/schema-validator/main.go --validate sample_response.json
//   go run ./cmd/schema-validator/main.go --generate-fixtures ./composer/...
//
// Exit codes:
//   0 = valid / compatible
//   1 = breaking changes detected
//   2 = invalid schema
package main

import (
	"encoding/json"
	"flag"
	"fmt"
	"os"
	"strings"

	"sdui-bff/internal/models"
)

func main() {
	validateFile := flag.String("validate", "", "Validate a single screen response JSON file")
	baseFile := flag.String("base", "", "Base schema version (JSON file)")
	newFile := flag.String("new", "", "New schema version to compare against base")
	flag.Parse()

	switch {
	case *validateFile != "":
		os.Exit(runValidate(*validateFile))
	case *baseFile != "" && *newFile != "":
		os.Exit(runCompare(*baseFile, *newFile))
	default:
		fmt.Fprintln(os.Stderr, "Usage: --validate <file> | --base <file> --new <file>")
		os.Exit(2)
	}
}

// ─────────────────────────────────────────────
// VALIDATE: checks a screen response against the schema contract
// ─────────────────────────────────────────────

func runValidate(path string) int {
	data, err := os.ReadFile(path)
	if err != nil {
		fmt.Fprintf(os.Stderr, "read error: %v\n", err)
		return 2
	}

	var resp models.ScreenResponse
	if err := json.Unmarshal(data, &resp); err != nil {
		fmt.Fprintf(os.Stderr, "JSON parse error: %v\n", err)
		return 2
	}

	errs := validateScreenResponse(resp)
	if len(errs) == 0 {
		fmt.Printf("✓ %s is valid (%d components, schema %s)\n",
			path, countComponents(resp.Screen), resp.SchemaVersion)
		return 0
	}

	fmt.Printf("✗ %s has %d validation error(s):\n", path, len(errs))
	for _, e := range errs {
		fmt.Printf("  [%s] %s\n", e.Path, e.Message)
	}
	return 1
}

// ─────────────────────────────────────────────
// COMPARE: detects breaking changes between two schema snapshots
// ─────────────────────────────────────────────

func runCompare(basePath, newPath string) int {
	baseData, err := os.ReadFile(basePath)
	if err != nil {
		fmt.Fprintf(os.Stderr, "read base: %v\n", err)
		return 2
	}
	newData, err := os.ReadFile(newPath)
	if err != nil {
		fmt.Fprintf(os.Stderr, "read new: %v\n", err)
		return 2
	}

	var base, newer models.ScreenResponse
	json.Unmarshal(baseData, &base)
	json.Unmarshal(newData, &newer)

	changes := diffSchemas(base, newer)

	hasBreaking := false
	for _, c := range changes {
		icon := "  +"
		if c.Breaking {
			icon = "  ✗"
			hasBreaking = true
		}
		fmt.Printf("%s [%s] %s\n", icon, c.Type, c.Description)
	}

	if len(changes) == 0 {
		fmt.Println("✓ No schema changes detected")
	} else if !hasBreaking {
		fmt.Printf("✓ %d additive change(s) — backward compatible\n", len(changes))
	} else {
		breakingCount := 0
		for _, c := range changes {
			if c.Breaking {
				breakingCount++
			}
		}
		fmt.Printf("✗ %d breaking change(s) detected — old clients will break\n", breakingCount)
		return 1
	}
	return 0
}

// ─────────────────────────────────────────────
// SCHEMA DIFF ENGINE
// ─────────────────────────────────────────────

type Change struct {
	Type        string // "component_added" | "component_removed" | "prop_added" | "prop_removed" | "type_changed"
	Description string
	Breaking    bool
}

func diffSchemas(base, newer models.ScreenResponse) []Change {
	var changes []Change

	// Collect all component types from each tree
	baseTypes := collectComponentTypes(base.Screen)
	newTypes := collectComponentTypes(newer.Screen)

	// Components removed = breaking (old server might have sent this type)
	for t := range baseTypes {
		if _, ok := newTypes[t]; !ok {
			changes = append(changes, Change{
				Type:        "component_removed",
				Description: fmt.Sprintf("component type %q removed — old clients rendering this will break", t),
				Breaking:    true,
			})
		}
	}

	// Components added = non-breaking (old clients skip unknown types)
	for t := range newTypes {
		if _, ok := baseTypes[t]; !ok {
			changes = append(changes, Change{
				Type:        "component_added",
				Description: fmt.Sprintf("new component type %q — old clients will render fallback", t),
				Breaking:    false,
			})
		}
	}

	// Schema version check
	baseMajor := majorVersion(base.SchemaVersion)
	newMajor := majorVersion(newer.SchemaVersion)
	if newMajor > baseMajor {
		changes = append(changes, Change{
			Type:        "major_version_bump",
			Description: fmt.Sprintf("major version %d → %d: ensure MinSupportedVersion is updated", baseMajor, newMajor),
			Breaking:    true,
		})
	}

	return changes
}

// ─────────────────────────────────────────────
// SCREEN RESPONSE VALIDATOR
// ─────────────────────────────────────────────

type ValidationIssue struct {
	Path    string
	Message string
}

func validateScreenResponse(resp models.ScreenResponse) []ValidationIssue {
	var issues []ValidationIssue

	if resp.SchemaVersion == "" {
		issues = append(issues, ValidationIssue{"root.schema_version", "required"})
	}
	if resp.ScreenID == "" {
		issues = append(issues, ValidationIssue{"root.screen_id", "required"})
	}
	if resp.RequestID == "" {
		issues = append(issues, ValidationIssue{"root.request_id", "required"})
	}
	if resp.TTLSeconds <= 0 {
		issues = append(issues, ValidationIssue{"root.ttl_seconds", "must be > 0"})
	}
	if resp.Metadata.UserID == "" {
		issues = append(issues, ValidationIssue{"metadata.user_id", "required"})
	}
	if resp.Metadata.GeneratedAt == "" {
		issues = append(issues, ValidationIssue{"metadata.generated_at", "required"})
	}

	// Validate the component tree
	walkValidateComponent(resp.Screen, "screen", &issues)
	return issues
}

func walkValidateComponent(comp models.UIComponent, path string, issues *[]ValidationIssue) {
	if comp.ID == "" {
		*issues = append(*issues, ValidationIssue{path + ".id", "required"})
	}
	if comp.Type == "" {
		*issues = append(*issues, ValidationIssue{path + ".type", "required"})
	}
	if comp.Version <= 0 {
		*issues = append(*issues, ValidationIssue{path + ".version", "must be > 0"})
	}

	// Type-specific required props
	switch comp.Type {
	case "text":
		if _, ok := comp.Props["content"]; !ok {
			*issues = append(*issues, ValidationIssue{path + ".props.content", "required for text component"})
		}
	case "image":
		if _, ok := comp.Props["url"]; !ok {
			*issues = append(*issues, ValidationIssue{path + ".props.url", "required for image component"})
		}
	case "button":
		if _, ok := comp.Props["label"]; !ok {
			*issues = append(*issues, ValidationIssue{path + ".props.label", "required for button component"})
		}
		if comp.Action == nil {
			*issues = append(*issues, ValidationIssue{path + ".action", "button should have an action"})
		}
	}

	// Action validation
	if comp.Action != nil {
		validActions := map[string]bool{
			"navigate": true, "api_call": true, "deep_link": true, "share": true, "dismiss": true,
		}
		if !validActions[comp.Action.Type] {
			*issues = append(*issues, ValidationIssue{
				path + ".action.type",
				fmt.Sprintf("unknown action type %q", comp.Action.Type),
			})
		}
	}

	// Fallback must differ in type
	if comp.Fallback != nil && comp.Fallback.Type == comp.Type {
		*issues = append(*issues, ValidationIssue{
			path + ".fallback.type",
			"fallback type must differ from parent (prevents render loops)",
		})
	}

	for i, child := range comp.Children {
		walkValidateComponent(child, fmt.Sprintf("%s.children[%d]", path, i), issues)
	}
}

// ─────────────────────────────────────────────
// HELPERS
// ─────────────────────────────────────────────

func collectComponentTypes(root models.UIComponent) map[string]int {
	counts := map[string]int{}
	var walk func(c models.UIComponent)
	walk = func(c models.UIComponent) {
		counts[c.Type]++
		for _, child := range c.Children {
			walk(child)
		}
	}
	walk(root)
	return counts
}

func countComponents(root models.UIComponent) int {
	n := 1
	for _, c := range root.Children {
		n += countComponents(c)
	}
	return n
}

func majorVersion(version string) int {
	parts := strings.SplitN(version, ".", 2)
	if len(parts) == 0 {
		return 0
	}
	v := 0
	fmt.Sscanf(parts[0], "%d", &v)
	return v
}
