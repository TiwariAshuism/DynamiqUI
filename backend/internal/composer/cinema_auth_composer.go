package composer

import (
	"sdui-bff/internal/models"
)

// ─────────────────────────────────────────────
// AUTH FLOW COMPOSERS
// ─────────────────────────────────────────────

func BuildCinemaSplashScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_splash",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "splash_screen",
			Style: &models.StyleProps{
				BackgroundColor: ds.Colors.Background,
				Width:           "match_parent",
				Height:          "match_parent",
			},
			Children: []models.UIComponent{
				{
					Type: "cinema_logo",
					ID:   "splash_logo",
					Props: map[string]interface{}{
						"text":  "CINEMA",
						"icon":  "movie",
						"color": "#e50914",
						"size":  "large",
					},
					Style: &models.StyleProps{
						MarginTop: 300,
					},
				},
			},
		},
	}
}

func BuildCinemaOnboardingScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_onboarding",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "onboarding_screen",
			Props: map[string]interface{}{
				"scroll_direction": "vertical",
			},
			Children: []models.UIComponent{
				{
					Type: "banner",
					ID:   "onboarding_banner",
					Props: map[string]interface{}{
						"background_url": "https://images.unsplash.com/photo-1626814026160-2237a95fc5a0?q=80&w=2070&auto=format&fit=crop",
						"gradient_type":  "bottom_scrim",
					},
					Style: &models.StyleProps{Height: "500dp"},
				},
				{
					Type: "container",
					ID:   "onboarding_content",
					Style: &models.StyleProps{
						PaddingStart: 24, PaddingEnd: 24, PaddingTop: 24,
					},
					Children: []models.UIComponent{
						textComponent("onboarding_title", "Unlimited movies, TV shows, and more.", "heading1"),
						textComponent("onboarding_subtitle", "Watch anywhere. Cancel anytime.", "body"),
						buttonComponent("get_started_btn", "GET STARTED", "primary", navigateAction("/signup")),
					},
				},
			},
		},
	}
}

func BuildCinemaLoginScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_login",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "login_screen",
			Style: &models.StyleProps{
				PaddingStart: 24, PaddingEnd: 24, PaddingTop: 60,
			},
			Children: []models.UIComponent{
				{
					Type: "cinema_logo",
					ID:   "login_logo",
					Props: map[string]interface{}{
						"text":  "CINEMA",
						"icon":  "movie",
						"color": "#e50914",
					},
				},
				{
					Type: "spacer",
					ID:   "login_spacer_1",
					Props: map[string]interface{}{"height_dp": 48},
				},
				{
					Type: "input",
					ID:   "login_email",
					Props: map[string]interface{}{
						"placeholder": "Email",
						"input_type":  "email",
					},
				},
				{
					Type: "spacer",
					ID:   "login_spacer_2",
					Props: map[string]interface{}{"height_dp": 16},
				},
				{
					Type: "input",
					ID:   "login_password",
					Props: map[string]interface{}{
						"placeholder": "Password",
						"input_type":  "password",
					},
				},
				{
					Type: "spacer",
					ID:   "login_spacer_3",
					Props: map[string]interface{}{"height_dp": 24},
				},
				buttonComponent("login_btn", "Sign In", "primary", navigateAction("/home")),
				{
					Type: "button",
					ID:   "forgot_password_btn",
					Props: map[string]interface{}{
						"label":   "Forgot Password?",
						"variant": "text",
					},
					Action: navigateAction("/forgot-password"),
				},
				{
					Type: "spacer",
					ID:   "login_spacer_4",
					Props: map[string]interface{}{"height_dp": 48},
				},
				{
					Type: "button",
					ID:   "goto_signup_btn",
					Props: map[string]interface{}{
						"label":   "New to Cinema? Sign up now",
						"variant": "ghost",
					},
					Action: navigateAction("/signup"),
				},
			},
		},
	}
}

func BuildCinemaSignupScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_signup",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "signup_screen",
			Style: &models.StyleProps{
				PaddingStart: 24, PaddingEnd: 24, PaddingTop: 60,
			},
			Children: []models.UIComponent{
				textComponent("signup_title", "Create an account", "heading1"),
				{
					Type: "spacer",
					ID:   "signup_spacer_1",
					Props: map[string]interface{}{"height_dp": 32},
				},
				{
					Type: "input",
					ID:   "signup_email",
					Props: map[string]interface{}{
						"placeholder": "Email",
						"input_type":  "email",
					},
				},
				{
					Type: "spacer",
					ID:   "signup_spacer_2",
					Props: map[string]interface{}{"height_dp": 16},
				},
				{
					Type: "input",
					ID:   "signup_password",
					Props: map[string]interface{}{
						"placeholder": "Password",
						"input_type":  "password",
					},
				},
				{
					Type: "spacer",
					ID:   "signup_spacer_3",
					Props: map[string]interface{}{"height_dp": 24},
				},
				buttonComponent("signup_submit_btn", "Sign Up", "primary", navigateAction("/home")),
				{
					Type: "spacer",
					ID:   "signup_spacer_4",
					Props: map[string]interface{}{"height_dp": 24},
				},
				{
					Type: "button",
					ID:   "goto_login_btn",
					Props: map[string]interface{}{
						"label":   "Already have an account? Log in",
						"variant": "text",
					},
					Action: navigateAction("/login"),
				},
			},
		},
	}
}

func BuildCinemaForgotPasswordScreen() *models.ScreenResponseV2 {
	ds := CinemaDesignSystem()

	return &models.ScreenResponseV2{
		SchemaVersion: "2.1.0",
		ScreenID:      "cinema_forgot_password",
		DesignSystem:  ds,
		Screen: models.UIComponent{
			Type: "container",
			ID:   "forgot_password_screen",
			Style: &models.StyleProps{
				PaddingStart: 24, PaddingEnd: 24, PaddingTop: 60,
			},
			Children: []models.UIComponent{
				textComponent("fp_title", "Forgot Password", "heading1"),
				textComponent("fp_subtitle", "Enter your email and we'll send you a link to reset your password.", "body"),
				{
					Type: "spacer",
					ID:   "fp_spacer_1",
					Props: map[string]interface{}{"height_dp": 32},
				},
				{
					Type: "input",
					ID:   "fp_email",
					Props: map[string]interface{}{
						"placeholder": "Email",
						"input_type":  "email",
					},
				},
				{
					Type: "spacer",
					ID:   "fp_spacer_2",
					Props: map[string]interface{}{"height_dp": 24},
				},
				buttonComponent("fp_send_btn", "Send Reset Link", "primary", nil),
			},
		},
	}
}
