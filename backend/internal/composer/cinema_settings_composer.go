package composer

import (
	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// SETTINGS SCREENS COMPOSER
// ─────────────────────────────────────────────

func BuildCinemaProfileScreen(userID string) *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	navbar := CinemaNavbar("/profile")

	sections := []models.UIComponent{
		{
			Type: "container",
			ID:   "profile_header",
			Style: &models.StyleProps{
				PaddingStart: 24, PaddingEnd: 24, PaddingTop: 32, PaddingBottom: 32,
			},
			Children: []models.UIComponent{
				{
					Type: "image",
					ID:   "profile_img",
					Props: map[string]interface{}{
						"url": "https://api.dicebear.com/7.x/avataaars/svg?seed=" + userID,
						"aspect_ratio": 1.0,
					},
					Style: &models.StyleProps{Width: "80dp", Height: "80dp", CornerRadius: 40},
				},
				textComponent("profile_name", "John Doe", "heading2"),
				textComponent("profile_email", "john.doe@example.com", "bodySmall"),
			},
		},
		buildSettingsRow("Account Settings", "manage_accounts", "/settings/account"),
		buildSettingsRow("App Settings", "settings", "/settings/app"),
		buildSettingsRow("Subscription", "card_membership", "/settings/subscription"),
		buildSettingsRow("Help", "help", "/help"),
		{
			Type: "button",
			ID:   "logout_btn",
			Props: map[string]interface{}{
				"label":   "Log Out",
				"variant": "ghost",
			},
			Action: navigateAction("/login"),
			Style: &models.StyleProps{MarginTop: 32, PaddingStart: 24, PaddingEnd: 24},
		},
	}

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_profile",
		DesignSystem:  ds,
		Navbar:        navbar,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "profile_screen",
			Props: map[string]interface{}{"scroll_direction": "vertical"},
			Children: sections,
		},
	}
}

func buildSettingsRow(label, icon, route string) models.UIComponent {
	return models.UIComponent{
		Type: "settings_row",
		ID:   "settings_" + label,
		Props: map[string]interface{}{
			"label": label,
			"icon":  icon,
		},
		Action: navigateAction(route),
	}
}

func BuildCinemaAccountSettingsScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "account_settings",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "account_settings_screen",
			Children: []models.UIComponent{
				textComponent("title", "Account Settings", "heading1"),
			},
		},
	}
}

func BuildCinemaAppSettingsScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "app_settings",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "app_settings_screen",
			Children: []models.UIComponent{
				textComponent("title", "App Settings", "heading1"),
				{
					Type: "checkbox",
					ID:   "autoplay",
					Props: map[string]interface{}{
						"label":   "Autoplay next episode",
						"checked": true,
					},
				},
				{
					Type: "checkbox",
					ID:   "downloads_wifi",
					Props: map[string]interface{}{
						"label":   "Downloads on Wi-Fi only",
						"checked": false,
					},
				},
			},
		},
	}
}

func BuildCinemaSubscriptionScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()
	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "subscription",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "subscription_screen",
			Children: []models.UIComponent{
				textComponent("title", "Choose your plan", "heading1"),
			},
		},
	}
}
