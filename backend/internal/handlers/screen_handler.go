package handlers

import (
	"log/slog"
	"net/http"

	"github.com/gin-gonic/gin"

	"sdui-bff/internal/composer"
	"sdui-bff/internal/services"
)

// ScreenHandler handles all SDUI screen endpoints.
type ScreenHandler struct {
	composer      *composer.UIComposer
	extraComposer *composer.ExtraScreensComposer
}

func NewScreenHandler(u services.UserService, c services.ContentService, r services.RecommendationService) *ScreenHandler {
	return &ScreenHandler{
		composer:      composer.NewUIComposer(u, c, r),
		extraComposer: composer.NewExtraScreensComposer(u, c),
	}
}

func screenRequestFromGin(c *gin.Context) composer.ScreenRequest {
	return composer.ScreenRequest{
		UserID:     c.GetHeader("X-User-ID"),
		Platform:   c.GetHeader("X-Platform"),
		AppVersion: c.GetHeader("X-App-Version"),
		Locale:     c.GetHeader("Accept-Language"),
		DeviceType: c.DefaultQuery("device_type", "phone"),
	}
}

// GetHomeScreen handles GET /v1/screen/home
//
//	@Summary		Home SDUI screen
//	@Description	Full home feed as ScreenResponse (schema_version, screen tree).
//	@Tags			screen
//	@Produce		json
//	@Param			X-User-ID		header		string	true	"User identity"
//	@Param			X-Platform		header		string	false	"e.g. android"
//	@Param			device_type		query		string	false	"phone, tv, tablet"	default(phone)
//	@Success		200	{object}	models.ScreenResponse
//	@Failure		401	{object}	map[string]string
//	@Failure		500	{object}	map[string]string
//	@Router			/screen/home [get]
//	@Security		UserIDHeader
func (h *ScreenHandler) GetHomeScreen(c *gin.Context) {
	req := screenRequestFromGin(c)

	if req.UserID == "" {
		// In production: extract from validated JWT, never trust header directly
		c.JSON(http.StatusUnauthorized, gin.H{"error": "missing user identity"})
		return
	}

	screen, err := h.composer.ComposeHomeScreen(c.Request.Context(), req)
	if err != nil {
		slog.Error("Failed to compose home screen",
			"user_id", req.UserID,
			"error", err,
			"request_id", c.GetString("request_id"),
		)
		c.JSON(http.StatusInternalServerError, gin.H{
			"error":      "screen_composition_failed",
			"request_id": c.GetString("request_id"),
		})
		return
	}

	// Cache-Control: allow CDN/client caching for TTL seconds
	c.Header("Cache-Control", "private, max-age=300")
	c.Header("X-Request-ID", c.GetString("request_id"))
	c.Header("X-Schema-Version", "2.1.0")

	c.JSON(http.StatusOK, screen)
}

// GetLibraryScreen handles GET /v1/screen/library
//
//	@Summary		Library SDUI screen
//	@Tags			screen
//	@Produce		json
//	@Param			X-User-ID	header		string	true	"User identity"
//	@Success		200	{object}	models.ScreenResponse
//	@Failure		401	{object}	map[string]string
//	@Failure		500	{object}	map[string]string
//	@Router			/screen/library [get]
//	@Security		UserIDHeader
func (h *ScreenHandler) GetLibraryScreen(c *gin.Context) {
	req := screenRequestFromGin(c)
	if req.UserID == "" {
		c.JSON(http.StatusUnauthorized, gin.H{"error": "missing user identity"})
		return
	}
	screen, err := h.extraComposer.ComposeLibraryScreen(c.Request.Context(), req)
	if err != nil {
		slog.Error("Failed to compose library screen",
			"user_id", req.UserID, "error", err,
			"request_id", c.GetString("request_id"),
		)
		c.JSON(http.StatusInternalServerError, gin.H{
			"error":      "screen_composition_failed",
			"request_id": c.GetString("request_id"),
		})
		return
	}
	c.Header("Cache-Control", "private, max-age=120")
	c.Header("X-Request-ID", c.GetString("request_id"))
	c.Header("X-Schema-Version", "2.1.0")
	c.JSON(http.StatusOK, screen)
}

// GetBrowseScreen handles GET /v1/screen/browse
//
//	@Summary		Browse / explore SDUI screen
//	@Tags			screen
//	@Produce		json
//	@Param			X-User-ID	header		string	true	"User identity"
//	@Success		200	{object}	models.ScreenResponse
//	@Failure		401	{object}	map[string]string
//	@Failure		500	{object}	map[string]string
//	@Router			/screen/browse [get]
//	@Security		UserIDHeader
func (h *ScreenHandler) GetBrowseScreen(c *gin.Context) {
	req := screenRequestFromGin(c)
	if req.UserID == "" {
		c.JSON(http.StatusUnauthorized, gin.H{"error": "missing user identity"})
		return
	}
	screen, err := h.extraComposer.ComposeBrowseScreen(c.Request.Context(), req)
	if err != nil {
		slog.Error("Failed to compose browse screen",
			"user_id", req.UserID, "error", err,
			"request_id", c.GetString("request_id"),
		)
		c.JSON(http.StatusInternalServerError, gin.H{
			"error":      "screen_composition_failed",
			"request_id": c.GetString("request_id"),
		})
		return
	}
	c.Header("Cache-Control", "private, max-age=300")
	c.Header("X-Request-ID", c.GetString("request_id"))
	c.Header("X-Schema-Version", "2.1.0")
	c.JSON(http.StatusOK, screen)
}

// GetDetailScreen handles GET /v1/screen/detail/:contentId
//
//	@Summary		Detail screen (stub)
//	@Tags			screen
//	@Produce		json
//	@Param			contentId	path		string	true	"Content id"
//	@Param			X-User-ID	header		string	true	"User identity"
//	@Success		200	{object}	map[string]string
//	@Router			/screen/detail/{contentId} [get]
//	@Security		UserIDHeader
func (h *ScreenHandler) GetDetailScreen(c *gin.Context) {
	// Detail screen composition follows same pattern
	contentID := c.Param("contentId")
	_ = contentID
	c.JSON(http.StatusOK, gin.H{"status": "not_implemented"})
}
