package handlers_test

import (
	"encoding/json"
	"testing"

	"sdui-bff/internal/handlers"
	"sdui-bff/internal/models"
)

func validTextComponent(id string) models.UIComponent {
	return models.UIComponent{
		Type: "text", ID: id, Version: 1,
		Props: map[string]interface{}{"content": "Hello", "text_style": "body"},
	}
}

func validButtonComponent(id string) models.UIComponent {
	import_json, _ := json.Marshal(models.NavigatePayload{Route: "/home", Transition: models.NavTransitionNone})
	return models.UIComponent{
		Type: "button", ID: id, Version: 1,
		Props:  map[string]interface{}{"label": "Click me", "variant": "primary"},
		Action: &models.UIAction{Type: "navigate", Payload: import_json},
	}
}

func TestValidateComponent_ValidTree(t *testing.T) {
	comp := models.UIComponent{
		Type: "container", ID: "root", Version: 1,
		Children: []models.UIComponent{
			{
				Type: "section", ID: "sec1", Version: 1,
				Children: []models.UIComponent{
					validTextComponent("txt1"),
					validButtonComponent("btn1"),
				},
			},
		},
	}
	result := handlers.ValidateComponent(comp)
	if !result.Valid {
		t.Errorf("expected valid, got errors: %+v", result.Errors)
	}
}

func TestValidateComponent_MissingID(t *testing.T) {
	comp := models.UIComponent{Type: "text", Version: 1,
		Props: map[string]interface{}{"content": "hi"},
	}
	result := handlers.ValidateComponent(comp)
	if result.Valid {
		t.Error("missing ID should fail validation")
	}
	if !containsError(result.Errors, "id is required") {
		t.Errorf("expected 'id is required' error, got: %+v", result.Errors)
	}
}

func TestValidateComponent_MissingType(t *testing.T) {
	comp := models.UIComponent{ID: "c1", Version: 1}
	result := handlers.ValidateComponent(comp)
	if result.Valid {
		t.Error("missing type should fail validation")
	}
}

func TestValidateComponent_ZeroVersion(t *testing.T) {
	comp := models.UIComponent{Type: "text", ID: "c1", Version: 0,
		Props: map[string]interface{}{"content": "hi"},
	}
	result := handlers.ValidateComponent(comp)
	if result.Valid {
		t.Error("version=0 should fail validation")
	}
}

func TestValidateComponent_TextMissingContent(t *testing.T) {
	comp := models.UIComponent{
		Type: "text", ID: "c1", Version: 1,
		Props: map[string]interface{}{"text_style": "body"}, // no "content"
	}
	result := handlers.ValidateComponent(comp)
	if result.Valid {
		t.Error("text without content should fail")
	}
	if !containsError(result.Errors, "props.content is required") {
		t.Errorf("expected content-missing error, got: %+v", result.Errors)
	}
}

func TestValidateComponent_ImageMissingURL(t *testing.T) {
	comp := models.UIComponent{
		Type: "image", ID: "c1", Version: 1,
		Props: map[string]interface{}{"content_desc": "alt text"},
	}
	result := handlers.ValidateComponent(comp)
	if result.Valid {
		t.Error("image without url should fail")
	}
}

func TestValidateComponent_ButtonMissingLabel(t *testing.T) {
	comp := models.UIComponent{
		Type: "button", ID: "c1", Version: 1,
		Props: map[string]interface{}{"variant": "primary"},
	}
	result := handlers.ValidateComponent(comp)
	if result.Valid {
		t.Error("button without label should fail")
	}
}

func TestValidateComponent_UnknownActionType(t *testing.T) {
	import_json, _ := json.Marshal(map[string]string{"foo": "bar"})
	comp := models.UIComponent{
		Type: "button", ID: "c1", Version: 1,
		Props:  map[string]interface{}{"label": "OK"},
		Action: &models.UIAction{Type: "frobulate", Payload: import_json},
	}
	result := handlers.ValidateComponent(comp)
	if result.Valid {
		t.Error("unknown action type should fail validation")
	}
	if !containsError(result.Errors, "unknown action type") {
		t.Errorf("expected unknown action type error, got: %+v", result.Errors)
	}
}

func TestValidateComponent_FallbackSameTypeDetected(t *testing.T) {
	comp := models.UIComponent{
		Type: "card", ID: "c1", Version: 1,
		Fallback: &models.UIComponent{
			Type: "card", ID: "c1_fallback", Version: 1,
		},
	}
	result := handlers.ValidateComponent(comp)
	if result.Valid {
		t.Error("fallback with same type as parent creates render loop — should fail")
	}
}

func TestValidateComponent_NestedErrorsReported(t *testing.T) {
	comp := models.UIComponent{
		Type: "container", ID: "root", Version: 1,
		Children: []models.UIComponent{
			{Type: "text", ID: "", Version: 1,  // missing ID
				Props: map[string]interface{}{"content": "hi"},
			},
			{Type: "image", ID: "img1", Version: 1, // missing url
				Props: map[string]interface{}{"content_desc": "x"},
			},
		},
	}
	result := handlers.ValidateComponent(comp)
	if result.Valid {
		t.Error("nested errors should bubble up to result")
	}
	if len(result.Errors) < 2 {
		t.Errorf("expected ≥2 errors, got %d: %+v", len(result.Errors), result.Errors)
	}
}

func TestValidateComponent_AllErrorsCollected_NotJustFirst(t *testing.T) {
	// 3 invalid children — all 3 errors must be collected
	comp := models.UIComponent{
		Type: "container", ID: "root", Version: 1,
		Children: []models.UIComponent{
			{Type: "text", Version: 1, Props: map[string]interface{}{"content": "ok"}}, // missing ID
			{ID: "c2", Version: 1},   // missing type
			{Type: "image", ID: "c3", Version: 1}, // missing url
		},
	}
	result := handlers.ValidateComponent(comp)
	if len(result.Errors) < 3 {
		t.Errorf("expected ≥3 collected errors, got %d", len(result.Errors))
	}
}

func containsError(errs []handlers.ValidationError, substr string) bool {
	for _, e := range errs {
		if stringContains(e.Message, substr) {
			return true
		}
	}
	return false
}

func stringContains(s, substr string) bool {
	for i := 0; i <= len(s)-len(substr); i++ {
		if s[i:i+len(substr)] == substr { return true }
	}
	return false
}
