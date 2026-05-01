package composer

import (
	"context"
	"sdui-bff/internal/models"
)

// ScreenComposer is the base interface for all screen builders.
type ScreenComposer interface {
	Compose(ctx context.Context, req ScreenRequest) (*models.ScreenResponseV2, error)
}

// Registry maps deep links or screen IDs to their composers.
type Registry struct {
	composers map[string]ScreenComposer
}

func NewRegistry() *Registry {
	return &Registry{
		composers: make(map[string]ScreenComposer),
	}
}

func (r *Registry) Register(route string, composer ScreenComposer) {
	r.composers[route] = composer
}

func (r *Registry) Get(route string) (ScreenComposer, bool) {
	// Simple exact match for now, could be improved with pattern matching
	c, ok := r.composers[route]
	return c, ok
}
