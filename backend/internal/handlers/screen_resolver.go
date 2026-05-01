package handlers

import (
	"net/http"
	"strings"

	"github.com/gin-gonic/gin"
	"sdui-bff/internal/composer"
)

type ScreenResolverHandler struct {
	registry *composer.Registry
}

func NewScreenResolverHandler(registry *composer.Registry) *ScreenResolverHandler {
	return &ScreenResolverHandler{registry: registry}
}

func (h *ScreenResolverHandler) Resolve(c *gin.Context) {
	path := c.Param("path")
	// Clean path and remove leading slash
	path = strings.TrimPrefix(path, "/")

	comp, ok := h.registry.Get(path)
	if !ok {
		c.JSON(http.StatusNotFound, gin.H{"error": "screen not found", "path": path})
		return
	}

	userID := c.GetHeader("X-User-ID")

	params := make(map[string]string)
	for _, param := range c.Params {
		params[param.Key] = param.Value
	}
	// Add query params
	for k, v := range c.Request.URL.Query() {
		if len(v) > 0 {
			params[k] = v[0]
		}
	}

	req := composer.ScreenRequest{
		UserID:     userID,
		Platform:   c.GetHeader("X-Platform"),
		AppVersion: c.GetHeader("X-App-Version"),
		Params:     params,
	}

	resp, err := comp.Compose(c.Request.Context(), req)
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"error": err.Error()})
		return
	}

	c.JSON(http.StatusOK, resp)
}
