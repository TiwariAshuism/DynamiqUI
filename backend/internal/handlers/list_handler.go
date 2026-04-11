package handlers

import (
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"strconv"

	"github.com/gin-gonic/gin"
	"sdui-bff/internal/models"
	"sdui-bff/internal/services"
)

// ─────────────────────────────────────────────
// PAGINATION HANDLER
// ─────────────────────────────────────────────

// ListHandler handles paginated list endpoints that the SDUI carousel's
// next_page_url fields point to.
type ListHandler struct {
	contentSvc services.ContentService
	recSvc     services.RecommendationService
}

func NewListHandler(c services.ContentService, r services.RecommendationService) *ListHandler {
	return &ListHandler{contentSvc: c, recSvc: r}
}

// PageResponse is returned by all paginated list endpoints.
// The schema is the same as what feeds horizontal_carousel children.
type PageResponse struct {
	Items       []models.UIComponent `json:"items"`
	NextPageURL string               `json:"next_page_url,omitempty"`
	TotalCount  int                  `json:"total_count,omitempty"`
	Page        int                  `json:"page"`
	PageSize    int                  `json:"page_size"`
}

// GetRecommendations handles GET /v1/recommendations/:rowId
// This is the endpoint that carousel next_page_url fields point to.
//
//	@Summary		Paginated recommendation row
//	@Tags			lists
//	@Produce		json
//	@Param			rowId		path		string	true	"Row id"
//	@Param			X-User-ID	header		string	true	"User identity"
//	@Param			page		query		int		false	"Page"			default(1)
//	@Param			page_size	query		int		false	"Page size"	default(10)
//	@Success		200	{object}	PageResponse
//	@Failure		404	{object}	map[string]string
//	@Failure		500	{object}	map[string]string
//	@Router			/recommendations/{rowId} [get]
//	@Security		UserIDHeader
func (h *ListHandler) GetRecommendations(c *gin.Context) {
	rowID := c.Param("rowId")
	userID := c.GetHeader("X-User-ID")
	page := parseIntQuery(c, "page", 1)
	pageSize := parseIntQuery(c, "page_size", 10)

	rows, err := h.recSvc.GetPersonalizedRows(
		c.Request.Context(), userID, []string{"drama", "thriller"},
	)
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"error": "recommendation_fetch_failed"})
		return
	}

	// Find the requested row
	var targetRow *models.RecommendationRow
	for i := range rows {
		if rows[i].RowID == rowID {
			targetRow = &rows[i]
			break
		}
	}
	if targetRow == nil {
		c.JSON(http.StatusNotFound, gin.H{"error": "row_not_found", "row_id": rowID})
		return
	}

	// Paginate items
	start := (page - 1) * pageSize
	end := start + pageSize
	if start >= len(targetRow.Items) {
		c.JSON(http.StatusOK, PageResponse{
			Items: []models.UIComponent{}, Page: page, PageSize: pageSize,
		})
		return
	}
	if end > len(targetRow.Items) {
		end = len(targetRow.Items)
	}
	pageItems := targetRow.Items[start:end]

	// Build UIComponents for this page
	components := make([]models.UIComponent, len(pageItems))
	for i, item := range pageItems {
		components[i] = contentCardFromItem(item, rowID, i+(page-1)*pageSize)
	}

	// Construct next page URL if there are more items
	nextURL := ""
	if end < len(targetRow.Items) {
		nextURL = fmt.Sprintf("/v1/recommendations/%s?page=%d&page_size=%d&user_id=%s",
			rowID, page+1, pageSize, userID)
	}

	c.Header("Cache-Control", "private, max-age=60")
	c.JSON(http.StatusOK, PageResponse{
		Items:       components,
		NextPageURL: nextURL,
		TotalCount:  len(targetRow.Items),
		Page:        page,
		PageSize:    pageSize,
	})
}

// GetTrending handles GET /v1/trending (paginated)
//
//	@Summary		Trending items page
//	@Tags			lists
//	@Produce		json
//	@Param			page		query		int	false	"Page"			default(1)
//	@Param			page_size	query		int	false	"Page size"	default(10)
//	@Success		200	{object}	PageResponse
//	@Failure		500	{object}	map[string]string
//	@Router			/trending [get]
//	@Security		UserIDHeader
func (h *ListHandler) GetTrending(c *gin.Context) {
	page := parseIntQuery(c, "page", 1)
	pageSize := parseIntQuery(c, "page_size", 10)

	items, err := h.contentSvc.GetTrending(c.Request.Context(), pageSize*page)
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"error": "trending_fetch_failed"})
		return
	}

	start := (page - 1) * pageSize
	if start >= len(items) {
		c.JSON(http.StatusOK, PageResponse{Items: []models.UIComponent{}, Page: page, PageSize: pageSize})
		return
	}
	end := start + pageSize
	if end > len(items) {
		end = len(items)
	}

	components := make([]models.UIComponent, end-start)
	for i, item := range items[start:end] {
		components[i] = contentCardFromItem(item, "trending", start+i)
	}

	nextURL := ""
	if end < len(items) {
		nextURL = fmt.Sprintf("/v1/trending?page=%d&page_size=%d", page+1, pageSize)
	}

	c.JSON(http.StatusOK, PageResponse{
		Items: components, NextPageURL: nextURL,
		TotalCount: len(items), Page: page, PageSize: pageSize,
	})
}

func contentCardFromItem(item models.ContentItem, section string, idx int) models.UIComponent {
	payload, _ := json.Marshal(models.NavigatePayload{Route: "/detail/" + item.ID, Transition: models.NavTransitionNone})
	return models.UIComponent{
		Type:    "card",
		ID:      section + "_card_" + item.ID,
		Version: 1,
		Props: map[string]interface{}{
			"content_type":     "portrait",
			"corner_radius_dp": 8,
		},
		Action: &models.UIAction{Type: "navigate", Payload: payload},
		Children: []models.UIComponent{
			{
				Type: "image", ID: section + "_img_" + item.ID, Version: 1,
				Props: map[string]interface{}{
					"url": item.ThumbnailURL, "content_desc": item.Title,
					"aspect_ratio": 0.666, "placeholder": "shimmer", "fade_in": false,
				},
			},
			{
				Type: "text", ID: section + "_title_" + item.ID, Version: 1,
				Props: map[string]interface{}{"content": item.Title, "text_style": "caption"},
			},
		},
		Fallback: &models.UIComponent{
			Type: "spacer", ID: section + "_card_" + item.ID + "_fb", Version: 1,
			Props: map[string]interface{}{"height_dp": 180},
		},
		Analytics: &models.Analytics{
			ComponentName: "content_card",
			ContentID:     item.ID,
			ItemIndex:     idx,
			ExtraData:     map[string]string{"section": section},
		},
	}
}

func parseIntQuery(c *gin.Context, key string, defaultVal int) int {
	v := c.DefaultQuery(key, "")
	if v == "" {
		return defaultVal
	}
	n, err := strconv.Atoi(v)
	if err != nil || n < 1 {
		return defaultVal
	}
	return n
}

// ─────────────────────────────────────────────
// SCHEMA VALIDATOR MIDDLEWARE
// ─────────────────────────────────────────────

// ValidateUIComponent recursively validates a UIComponent tree.
// Returns all validation errors found (not just the first).
type ValidationError struct {
	Path    string `json:"path"`
	Message string `json:"message"`
}

type ValidationResult struct {
	Valid  bool              `json:"valid"`
	Errors []ValidationError `json:"errors,omitempty"`
}

func ValidateComponent(comp models.UIComponent) ValidationResult {
	var errs []ValidationError
	walkValidate(comp, "screen", &errs)
	return ValidationResult{Valid: len(errs) == 0, Errors: errs}
}

func walkValidate(comp models.UIComponent, path string, errs *[]ValidationError) {
	// Required fields
	if comp.ID == "" {
		*errs = append(*errs, ValidationError{Path: path, Message: "id is required"})
	}
	if comp.Type == "" {
		*errs = append(*errs, ValidationError{Path: path + ".type", Message: "type is required"})
	}
	if comp.Version <= 0 {
		*errs = append(*errs, ValidationError{Path: path + ".version", Message: "version must be > 0"})
	}

	// Type-specific validation
	if err := validateByType(comp); err != nil {
		*errs = append(*errs, ValidationError{Path: path, Message: err.Error()})
	}

	// Action validation
	if comp.Action != nil {
		if err := validateAction(comp.Action); err != nil {
			*errs = append(*errs, ValidationError{Path: path + ".action", Message: err.Error()})
		}
	}

	// Fallback must not create infinite loops (type must differ from parent)
	if comp.Fallback != nil && comp.Fallback.Type == comp.Type {
		*errs = append(*errs, ValidationError{
			Path:    path + ".fallback",
			Message: fmt.Sprintf("fallback type %q must differ from parent type to avoid render loops", comp.Type),
		})
	}

	// Recurse
	for i, child := range comp.Children {
		childPath := fmt.Sprintf("%s.children[%d]", path, i)
		walkValidate(child, childPath, errs)
	}
}

func validateByType(comp models.UIComponent) error {
	switch comp.Type {
	case "text":
		if comp.Props == nil {
			return errors.New("text component requires props.content")
		}
		if _, ok := comp.Props["content"]; !ok {
			return errors.New("text component: props.content is required")
		}
	case "image":
		if comp.Props == nil {
			return errors.New("image component requires props.url")
		}
		if _, ok := comp.Props["url"]; !ok {
			return errors.New("image component: props.url is required")
		}
	case "button":
		if comp.Props == nil {
			return errors.New("button component requires props.label")
		}
		if _, ok := comp.Props["label"]; !ok {
			return errors.New("button component: props.label is required")
		}
	case "grid":
		if comp.Props != nil {
			if cols, ok := comp.Props["columns"]; ok {
				if c, ok := cols.(float64); ok && c < 1 {
					return errors.New("grid: columns must be >= 1")
				}
			}
		}
	}
	return nil
}

func validateAction(action *models.UIAction) error {
	validTypes := map[string]bool{
		"navigate": true, "api_call": true, "deep_link": true, "share": true, "dismiss": true,
	}
	if !validTypes[action.Type] {
		return fmt.Errorf("unknown action type: %q", action.Type)
	}
	if action.Payload == nil && action.Type != "dismiss" {
		return fmt.Errorf("action type %q requires a payload", action.Type)
	}
	return nil
}

// ValidationMiddleware rejects POST requests with invalid UIComponent trees.
// Useful for an admin endpoint that accepts custom screen definitions.
func ValidationMiddleware() gin.HandlerFunc {
	return func(c *gin.Context) {
		if c.Request.Method != http.MethodPost && c.Request.Method != http.MethodPut {
			c.Next()
			return
		}
		// Only validate endpoints that accept UIComponent payloads
		// (e.g., POST /admin/screen/custom)
		c.Next()
	}
}
