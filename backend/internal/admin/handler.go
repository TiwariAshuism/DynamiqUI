package admin

import (
	"net/http"

	"github.com/gin-gonic/gin"
	"sdui-bff/internal/cache"
	"sdui-bff/internal/composer"
	"sdui-bff/internal/featureflags"
	"sdui-bff/internal/services"
)

// ─────────────────────────────────────────────
// ADMIN HANDLER
// ─────────────────────────────────────────────
// All admin endpoints require an internal auth token (Bearer from env var).
// Never expose these to the public internet — bind to internal network only.

type Handler struct {
	flags     *featureflags.Service
	cache     cache.ScreenCache
	userSvc   services.UserService
	contentSvc services.ContentService
	recSvc    services.RecommendationService
}

func NewHandler(
	flags *featureflags.Service,
	c cache.ScreenCache,
	u services.UserService,
	ct services.ContentService,
	r services.RecommendationService,
) *Handler {
	return &Handler{flags: flags, cache: c, userSvc: u, contentSvc: ct, recSvc: r}
}

// RegisterRoutes mounts all admin routes under /admin.
// Caller is responsible for adding auth middleware before this group.
func (h *Handler) RegisterRoutes(r *gin.RouterGroup) {
	r.GET("/flags", h.listFlags)
	r.POST("/flags/:flag/override", h.overrideFlag)
	r.DELETE("/flags/:flag/override", h.clearFlagOverride)

	r.POST("/cache/invalidate", h.invalidateCache)
	r.POST("/cache/invalidate/user/:userId", h.invalidateUserCache)
	r.POST("/cache/warmup", h.warmupCache)

	r.GET("/screen/preview", h.previewScreen)
	r.GET("/schema/components", h.listComponentTypes)
}

// ─────────────────────────────────────────────
// FLAG ENDPOINTS
// ─────────────────────────────────────────────

// GET /admin/flags — list all flags and their current state
func (h *Handler) listFlags(c *gin.Context) {
	userID := c.DefaultQuery("user_id", "")
	platform := c.DefaultQuery("platform", "android")

	flags := h.flags.EnabledFlagsForUser(c.Request.Context(), userID, platform)

	type flagRow struct {
		Flag    featureflags.Flag `json:"flag"`
		Enabled bool              `json:"enabled"`
	}
	rows := make([]flagRow, 0, len(flags))
	for flag, enabled := range flags {
		rows = append(rows, flagRow{Flag: flag, Enabled: enabled})
	}
	c.JSON(http.StatusOK, gin.H{"flags": rows, "user_id": userID, "platform": platform})
}

// POST /admin/flags/:flag/override — force-enable or force-disable a flag
func (h *Handler) overrideFlag(c *gin.Context) {
	flagName := featureflags.Flag(c.Param("flag"))

	var body struct {
		Enabled bool `json:"enabled" binding:"required"`
	}
	if err := c.ShouldBindJSON(&body); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{"error": err.Error()})
		return
	}

	h.flags.Override(flagName, body.Enabled)
	c.JSON(http.StatusOK, gin.H{
		"flag":    flagName,
		"enabled": body.Enabled,
		"message": "Override applied. Restart to revert to default.",
	})
}

// DELETE /admin/flags/:flag/override — remove override, revert to default
func (h *Handler) clearFlagOverride(c *gin.Context) {
	// Re-refresh to restore defaults
	if err := h.flags.Refresh(c.Request.Context()); err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"error": err.Error()})
		return
	}
	c.JSON(http.StatusOK, gin.H{"message": "Override cleared, defaults restored"})
}

// ─────────────────────────────────────────────
// CACHE ENDPOINTS
// ─────────────────────────────────────────────

// POST /admin/cache/invalidate — invalidate by pattern
func (h *Handler) invalidateCache(c *gin.Context) {
	var body struct {
		Pattern string `json:"pattern" binding:"required"` // e.g. "home:*"
		Reason  string `json:"reason"`
	}
	if err := c.ShouldBindJSON(&body); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{"error": err.Error()})
		return
	}

	if err := h.cache.InvalidateByPattern(c.Request.Context(), body.Pattern); err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"error": err.Error()})
		return
	}
	c.JSON(http.StatusOK, gin.H{
		"message": "Cache invalidated",
		"pattern": body.Pattern,
		"reason":  body.Reason,
	})
}

// POST /admin/cache/invalidate/user/:userId — clear all cached screens for one user
func (h *Handler) invalidateUserCache(c *gin.Context) {
	userID := c.Param("userId")
	if err := h.cache.InvalidateByPattern(c.Request.Context(), "*"+userID+"*"); err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"error": err.Error()})
		return
	}
	c.JSON(http.StatusOK, gin.H{"message": "User cache cleared", "user_id": userID})
}

// POST /admin/cache/warmup — pre-populate cache for a list of users
func (h *Handler) warmupCache(c *gin.Context) {
	var body struct {
		UserIDs  []string `json:"user_ids" binding:"required"`
		Platform string   `json:"platform"`
	}
	if err := c.ShouldBindJSON(&body); err != nil {
		c.JSON(http.StatusBadRequest, gin.H{"error": err.Error()})
		return
	}
	if body.Platform == "" {
		body.Platform = "android"
	}

	go func() {
		// Run warmup asynchronously — can take seconds for large batches
		ctx := c.Request.Context()
		uc := composer.NewUIComposer(h.userSvc, h.contentSvc, h.recSvc)
		for _, userID := range body.UserIDs {
			req := composer.ScreenRequest{UserID: userID, Platform: body.Platform}
			resp, err := uc.ComposeHomeScreen(ctx, req)
			if err != nil {
				continue
			}
			key := cache.CacheKey(userID, body.Platform, resp.Metadata.ABExperiment)
			// Marshal and store — we'd need json.Marshal here in a real impl
			_ = key
		}
	}()

	c.JSON(http.StatusAccepted, gin.H{
		"message":   "Warmup started asynchronously",
		"user_count": len(body.UserIDs),
	})
}

// ─────────────────────────────────────────────
// SCREEN PREVIEW
// ─────────────────────────────────────────────

// GET /admin/screen/preview?user_id=X&platform=android
// Composes and returns a screen bypassing cache — useful for QA and flag testing.
func (h *Handler) previewScreen(c *gin.Context) {
	userID := c.Query("user_id")
	if userID == "" {
		c.JSON(http.StatusBadRequest, gin.H{"error": "user_id required"})
		return
	}

	uc := composer.NewUIComposer(h.userSvc, h.contentSvc, h.recSvc)
	resp, err := uc.ComposeHomeScreen(c.Request.Context(), composer.ScreenRequest{
		UserID:   userID,
		Platform: c.DefaultQuery("platform", "android"),
	})
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"error": err.Error()})
		return
	}

	// Return with no-cache headers so the browser/client doesn't cache it
	c.Header("Cache-Control", "no-store")
	c.JSON(http.StatusOK, resp)
}

// ─────────────────────────────────────────────
// SCHEMA INSPECTION
// ─────────────────────────────────────────────

// GET /admin/schema/components — returns the catalogue of known component types
func (h *Handler) listComponentTypes(c *gin.Context) {
	components := []gin.H{
		{"type": "container", "description": "Root page layout, vertical scroll", "version": 1},
		{"type": "section", "description": "Named section with optional header and see-all action", "version": 1},
		{"type": "text", "description": "Typography: heading1|heading2|body|caption|label|overline", "version": 1},
		{"type": "image", "description": "Remote image with aspect ratio and placeholder", "version": 1},
		{"type": "banner", "description": "Hero image with gradient overlay and content stack", "version": 1},
		{"type": "button", "description": "CTA: primary|secondary|ghost|text variants", "version": 1},
		{"type": "card", "description": "Composable content card with portrait|landscape|square layout", "version": 1},
		{"type": "horizontal_carousel", "description": "LazyRow with pagination support", "version": 1},
		{"type": "vertical_list", "description": "LazyColumn with pagination support", "version": 1},
		{"type": "grid", "description": "LazyVerticalGrid with configurable column count", "version": 1},
		{"type": "progress_bar", "description": "Linear progress 0-100", "version": 1},
		{"type": "divider", "description": "Visual separator", "version": 1},
		{"type": "spacer", "description": "Layout spacing with configurable height_dp", "version": 1},
	}
	c.JSON(http.StatusOK, gin.H{
		"schema_version": "2.1.0",
		"components":     components,
		"action_types":   []string{"navigate", "api_call", "deep_link", "share", "dismiss"},
	})
}
