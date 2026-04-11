package handlers

import (
	"net/http"

	"github.com/gin-gonic/gin"

	"sdui-bff/internal/composer"
)

// CinemaScreenHandler serves the Cinema app's SDUI screens.
// Each endpoint returns a ScreenResponseV2 containing:
//   - design_system  (colors, typography, spacing, component tokens)
//   - navbar         (top bar + bottom nav items with active state)
//   - screen         (full UI component tree)
type CinemaScreenHandler struct{}

func NewCinemaScreenHandler() *CinemaScreenHandler {
	return &CinemaScreenHandler{}
}

// GetCinemaHome — GET /v1/cinema/home
//
//	@Summary		Cinema home screen
//	@Description	ScreenResponseV2 with design_system, navbar, and screen tree.
//	@Tags			cinema
//	@Produce		json
//	@Param			X-User-ID	header		string	true	"User identity"
//	@Success		200	{object}	models.ScreenResponseV2
//	@Failure		401	{object}	map[string]string
//	@Router			/cinema/home [get]
//	@Security		UserIDHeader
func (h *CinemaScreenHandler) GetCinemaHome(c *gin.Context) {
	userID := c.GetString("user_id") // set by UserAuthMiddleware from JWT
	if userID == "" {
		userID = c.GetHeader("X-User-ID")
	}
	if userID == "" {
		c.JSON(http.StatusUnauthorized, gin.H{"error": "missing user identity"})
		return
	}

	resp := composer.BuildCinemaHomeScreen(c.Request.Context(), userID)

	c.Header("Cache-Control", "private, max-age=300")
	c.Header("X-Request-ID", c.GetString("request_id"))
	c.Header("X-Schema-Version", "2.1.0")
	c.Header("X-Design-System-Version", resp.DesignSystem.Version)
	c.JSON(http.StatusOK, resp)
}

// GetCinemaLibrary — GET /v1/cinema/library
//
//	@Summary		Cinema library screen
//	@Tags			cinema
//	@Produce		json
//	@Param			X-User-ID	header		string	true	"User identity"
//	@Success		200	{object}	models.ScreenResponseV2
//	@Failure		401	{object}	map[string]string
//	@Router			/cinema/library [get]
//	@Security		UserIDHeader
func (h *CinemaScreenHandler) GetCinemaLibrary(c *gin.Context) {
	userID := c.GetString("user_id")
	if userID == "" {
		userID = c.GetHeader("X-User-ID")
	}
	if userID == "" {
		c.JSON(http.StatusUnauthorized, gin.H{"error": "missing user identity"})
		return
	}

	resp := composer.BuildCinemaLibraryScreen(userID)

	c.Header("Cache-Control", "private, max-age=120")
	c.Header("X-Request-ID", c.GetString("request_id"))
	c.Header("X-Schema-Version", "2.1.0")
	c.JSON(http.StatusOK, resp)
}

// GetCinemaSearch — GET /v1/cinema/search?q=term
//
//	@Summary		Cinema search
//	@Tags			cinema
//	@Produce		json
//	@Param			X-User-ID	header		string	true	"User identity"
//	@Param			q			query		string	false	"Search query"
//	@Success		200	{object}	models.ScreenResponseV2
//	@Router			/cinema/search [get]
//	@Security		UserIDHeader
func (h *CinemaScreenHandler) GetCinemaSearch(c *gin.Context) {
	userID := c.GetString("user_id")
	if userID == "" {
		userID = c.GetHeader("X-User-ID")
	}
	query := c.DefaultQuery("q", "")

	resp := composer.BuildCinemaSearchScreen(c.Request.Context(), userID, query)

	c.Header("Cache-Control", "no-store") // search results never cached
	c.JSON(http.StatusOK, resp)
}

// GetCinemaDetail — GET /v1/cinema/detail/:contentId
//
//	@Summary		Cinema title detail
//	@Tags			cinema
//	@Produce		json
//	@Param			contentId	path		string	true	"Content id"
//	@Param			X-User-ID	header		string	true	"User identity"
//	@Success		200	{object}	models.ScreenResponseV2
//	@Failure		400	{object}	map[string]string
//	@Failure		500	{object}	map[string]string
//	@Router			/cinema/detail/{contentId} [get]
//	@Security		UserIDHeader
func (h *CinemaScreenHandler) GetCinemaDetail(c *gin.Context) {
	userID := c.GetString("user_id")
	if userID == "" {
		userID = c.GetHeader("X-User-ID")
	}
	contentID := c.Param("contentId")
	if contentID == "" {
		c.JSON(http.StatusBadRequest, gin.H{"error": "contentId required"})
		return
	}

	resp, err := composer.BuildCinemaDetailScreen(c.Request.Context(), userID, contentID)
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"error": err.Error()})
		return
	}

	c.Header("Cache-Control", "private, max-age=600")
	c.JSON(http.StatusOK, resp)
}
