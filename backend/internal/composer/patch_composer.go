package composer

import (
	"context"
	"encoding/json"
	"fmt"
	"log/slog"

	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// PARTIAL SCREEN UPDATES
// ─────────────────────────────────────────────
//
// Problem: after a user adds content to their watchlist, the UI needs to
// update the "Continue Watching" row — but re-fetching the entire home screen
// is expensive (fan-out to all three services, 100-200ms).
//
// Solution: ComponentPatch — a surgical update to one section of the UI tree.
//
// The client sends: PATCH /v1/screen/component/:componentId
// The BFF returns: ComponentPatchResponse — just the updated component subtree
//
// The Android client applies the patch to its in-memory screen tree using the
// same immutable tree-surgery pattern as the pagination system.

// ─────────────────────────────────────────────
// PATCH MODELS
// ─────────────────────────────────────────────

// ComponentPatchResponse is a minimal response containing one updated component.
type ComponentPatchResponse struct {
	ComponentID string           `json:"component_id"`
	Component   models.UIComponent `json:"component"`
	TTLSeconds  int              `json:"ttl_seconds"`
}

// PatchOperation describes what to do with the component.
type PatchOperation string

const (
	PatchOpReplace PatchOperation = "replace" // swap entire subtree
	PatchOpAppend  PatchOperation = "append"  // append children (pagination-like)
	PatchOpRemove  PatchOperation = "remove"  // hide component (e.g., remove ad after action)
)

// PatchRequest — client-driven component refresh request.
type PatchRequest struct {
	UserID      string         `json:"user_id"`
	ComponentID string         `json:"component_id"`
	Operation   PatchOperation `json:"operation"`
	// Trigger: why is this refresh needed?
	// Helps the BFF fetch only the relevant data, not everything.
	Trigger string `json:"trigger"` // "watchlist_add" | "rating_given" | "continue_watching_update"
}

// ─────────────────────────────────────────────
// PATCH COMPOSER
// ─────────────────────────────────────────────

type PatchComposer struct {
	inner     *UIComposer
	patchFns  map[string]PatchFn
}

// PatchFn is a function that re-builds a specific component given a trigger.
type PatchFn func(ctx context.Context, userID, trigger string) (*models.UIComponent, error)

func NewPatchComposer(inner *UIComposer) *PatchComposer {
	pc := &PatchComposer{
		inner:    inner,
		patchFns: make(map[string]PatchFn),
	}
	pc.registerDefaultPatchers()
	return pc
}

func (pc *PatchComposer) registerDefaultPatchers() {
	// "section_continue_watching" — re-fetch just continue watching items
	pc.patchFns["section_continue_watching"] = func(ctx context.Context, userID, trigger string) (*models.UIComponent, error) {
		items, err := pc.inner.contentSvc.GetContinueWatching(ctx, userID)
		if err != nil {
			return nil, err
		}
		section := buildContinueWatchingSection(items)
		return &section, nil
	}

	// "section_trending" — re-fetch trending row
	pc.patchFns["section_trending"] = func(ctx context.Context, userID, _ string) (*models.UIComponent, error) {
		items, err := pc.inner.contentSvc.GetTrending(ctx, 10)
		if err != nil {
			return nil, err
		}
		section := buildTrendingSection(items)
		return &section, nil
	}
}

// ApplyPatch fetches and returns an updated component.
func (pc *PatchComposer) ApplyPatch(ctx context.Context, req PatchRequest) (*ComponentPatchResponse, error) {
	patcher, ok := pc.patchFns[req.ComponentID]
	if !ok {
		slog.Warn("No patcher registered for component", "component_id", req.ComponentID)
		return nil, fmt.Errorf("no patcher for component %q", req.ComponentID)
	}

	component, err := patcher(ctx, req.UserID, req.Trigger)
	if err != nil {
		return nil, fmt.Errorf("patch failed: %w", err)
	}

	return &ComponentPatchResponse{
		ComponentID: req.ComponentID,
		Component:   *component,
		TTLSeconds:  60, // patches have shorter TTL than full screens
	}, nil
}

// ─────────────────────────────────────────────
// DIFF ENGINE — detect which components changed between two screen versions
// ─────────────────────────────────────────────

// ScreenDiff represents the minimum set of patch operations to transform
// oldScreen into newScreen. Used for efficient delta updates.
type ScreenDiff struct {
	Added    []models.UIComponent
	Removed  []string // component IDs
	Modified []ComponentPatch
}

type ComponentPatch struct {
	ComponentID string
	OldVersion  int
	NewVersion  int
	NewComponent models.UIComponent
}

// DiffScreens computes the minimum change set between two screen versions.
// In production: used by the BFF to send only changed components to clients
// that support incremental updates (app version >= 3.0.0).
func DiffScreens(old, new models.ScreenResponse) ScreenDiff {
	oldIndex := indexComponents(old.Screen)
	newIndex := indexComponents(new.Screen)

	var diff ScreenDiff

	// Find added and modified
	for id, newComp := range newIndex {
		oldComp, exists := oldIndex[id]
		if !exists {
			diff.Added = append(diff.Added, newComp)
			continue
		}
		// Compare by serializing to JSON — robust but not cheap
		// In production: add a content hash to UIComponent for O(1) comparison
		oldJSON, _ := json.Marshal(oldComp)
		newJSON, _ := json.Marshal(newComp)
		if string(oldJSON) != string(newJSON) {
			diff.Modified = append(diff.Modified, ComponentPatch{
				ComponentID:  id,
				OldVersion:   oldComp.Version,
				NewVersion:   newComp.Version,
				NewComponent: newComp,
			})
		}
	}

	// Find removed
	for id := range oldIndex {
		if _, exists := newIndex[id]; !exists {
			diff.Removed = append(diff.Removed, id)
		}
	}

	return diff
}

func indexComponents(root models.UIComponent) map[string]models.UIComponent {
	index := make(map[string]models.UIComponent)
	var walk func(models.UIComponent)
	walk = func(comp models.UIComponent) {
		if comp.ID != "" {
			index[comp.ID] = comp
		}
		for _, child := range comp.Children {
			walk(child)
		}
	}
	walk(root)
	return index
}

