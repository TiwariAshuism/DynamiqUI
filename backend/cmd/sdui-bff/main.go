// @title SDUI BFF API
// @version 1.0
// @description Server-driven UI backend-for-frontend. JSON screen envelopes for mobile clients.
// @description Most /v1 routes require header **X-User-ID** (dev stand-in for auth).
//
// @host localhost:8080
// @BasePath /v1
//
// @tag.name screen
// @tag.description Classic SDUI screens (ScreenResponse)
//
// @tag.name cinema
// @tag.description Cinema flows (ScreenResponseV2: design_system + navbar + screen)
//
// @tag.name lists
// @tag.description Paginated rows for carousels
//
// @tag.name experiments
// @tag.description A/B experiment reporting
//
// @tag.name realtime
// @tag.description Server-Sent Events
//
// @securityDefinitions.apikey UserIDHeader
// @in header
// @name X-User-ID
//
//go:generate go run github.com/swaggo/swag/cmd/swag@v1.16.3 init -g main.go -o docs -d .,../../internal/handlers,../../internal/models --parseDependency --parseInternal
package main

import (
	"context"
	"log/slog"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/gin-gonic/gin"
	swaggerFiles "github.com/swaggo/files"
	ginSwagger "github.com/swaggo/gin-swagger"

	_ "sdui-bff/cmd/sdui-bff/docs" // swagger generated

	"sdui-bff/internal/admin"
	"sdui-bff/internal/cache"
	"sdui-bff/internal/featureflags"
	"sdui-bff/internal/composer"
	"sdui-bff/internal/handlers"
	"sdui-bff/internal/middleware"
	"sdui-bff/internal/observability"
	"sdui-bff/internal/services"
)

func main() {
	logger := slog.New(slog.NewJSONHandler(os.Stdout, &slog.HandlerOptions{Level: slog.LevelInfo}))
	slog.SetDefault(logger)

	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()

	// Observability
	otelProvider, otelShutdown, err := observability.Init(ctx, env("OTLP_ENDPOINT", "http://localhost:4318"))
	if err != nil {
		slog.Warn("OpenTelemetry init failed", "error", err)
	} else {
		defer otelShutdown(ctx)
	}

	// Cache
	var screenCache cache.ScreenCache
	if redisAddr := env("REDIS_ADDR", ""); redisAddr != "" {
		screenCache = cache.NewRedisCache(redisAddr, env("REDIS_PASSWORD", ""), 0)
	} else {
		screenCache = cache.NewInMemoryCache()
	}

	// Feature flags
	flagSvc := featureflags.NewService()
	flagSvc.StartRefreshLoop(ctx)

	// Services
	userSvc := services.NewUserService()
	contentSvc := services.NewContentService()
	recSvc := services.NewRecommendationService()

	// Handlers
	screenHandler := handlers.NewScreenHandler(userSvc, contentSvc, recSvc)
	listHandler := handlers.NewListHandler(contentSvc, recSvc)
	experimentHandler := handlers.NewExperimentHandler()
	adminHandler := admin.NewHandler(flagSvc, screenCache, userSvc, contentSvc, recSvc)

	if env("GIN_MODE", "release") == "release" {
		gin.SetMode(gin.ReleaseMode)
	}
	router := gin.New()
	router.Use(gin.Recovery(), middleware.RequestLogger(), middleware.RequestID(), middleware.SchemaVersionNegotiator())
	if otelProvider != nil {
		router.Use(observability.TracingMiddleware(otelProvider.Tracer))
		router.Use(observability.MetricsMiddleware(otelProvider))
	}

	router.GET("/health", observability.HealthHandler(
		func(ctx context.Context) error { return nil },
		func(ctx context.Context) error { _, err := userSvc.GetProfile(ctx, "__health__"); return err },
		func(ctx context.Context) error { _, err := contentSvc.GetTrending(ctx, 1); return err },
	))
	router.GET("/ready", func(c *gin.Context) { c.JSON(http.StatusOK, gin.H{"status": "ready"}) })

	// OpenAPI UI + spec (no auth)
	router.GET("/swagger/*any", ginSwagger.WrapHandler(swaggerFiles.Handler))

	v1 := router.Group("/v1")
	v1.Use(middleware.UserAuthMiddleware())

	// Generic SDUI screens (original)
	v1.GET("/screen/home", screenHandler.GetHomeScreen)
	v1.GET("/screen/library", screenHandler.GetLibraryScreen)
	v1.GET("/screen/browse", screenHandler.GetBrowseScreen)
	v1.GET("/screen/detail/:contentId", screenHandler.GetDetailScreen)
	v1.GET("/recommendations/:rowId", listHandler.GetRecommendations)
	v1.GET("/trending", listHandler.GetTrending)
	v1.POST("/experiments/events", experimentHandler.BatchEvents)
	v1.POST("/experiments/exposure", experimentHandler.RecordExposure)
	v1.GET("/experiments/results/:experimentName", experimentHandler.GetResults)

	// Unified Screen Resolver (OOPS Based)
	registry := composer.NewRegistry()
	registry.Register("home", &composer.HomeComposer{BaseComposer: composer.BaseComposer{ScreenID: "home"}})
	registry.Register("auth/splash", &composer.SplashComposer{BaseComposer: composer.BaseComposer{ScreenID: "splash"}})
	registry.Register("auth/onboarding", &composer.OnboardingComposer{BaseComposer: composer.BaseComposer{ScreenID: "onboarding"}})
	registry.Register("auth/login", &composer.LoginComposer{BaseComposer: composer.BaseComposer{ScreenID: "login"}})
	registry.Register("auth/signup", &composer.SignupComposer{BaseComposer: composer.BaseComposer{ScreenID: "signup"}})
	registry.Register("auth/forgot-password", &composer.ForgotPasswordComposer{BaseComposer: composer.BaseComposer{ScreenID: "forgot_password"}})
	registry.Register("search", &composer.SearchComposer{BaseComposer: composer.BaseComposer{ScreenID: "search"}})
	registry.Register("hot", &composer.HotComposer{BaseComposer: composer.BaseComposer{ScreenID: "hot"}})
	registry.Register("library", &composer.LibraryComposer{BaseComposer: composer.BaseComposer{ScreenID: "library"}})
	registry.Register("downloads", &composer.DownloadsComposer{BaseComposer: composer.BaseComposer{ScreenID: "downloads"}})
	registry.Register("watchlist", &composer.WatchlistComposer{BaseComposer: composer.BaseComposer{ScreenID: "watchlist"}})
	registry.Register("profiles", &composer.ProfileSelectionComposer{BaseComposer: composer.BaseComposer{ScreenID: "profiles"}})
	registry.Register("detail", &composer.DetailComposerV2{BaseComposer: composer.BaseComposer{ScreenID: "detail"}})
	registry.Register("player", &composer.PlayerComposer{BaseComposer: composer.BaseComposer{ScreenID: "player"}})
	registry.Register("episodes", &composer.EpisodesComposer{BaseComposer: composer.BaseComposer{ScreenID: "episodes"}})
	registry.Register("trailer", &composer.TrailerComposer{BaseComposer: composer.BaseComposer{ScreenID: "trailer"}})
	registry.Register("profile", &composer.ProfileComposer{BaseComposer: composer.BaseComposer{ScreenID: "profile"}})
	registry.Register("settings/account", &composer.AccountSettingsComposer{BaseComposer: composer.BaseComposer{ScreenID: "account_settings"}})
	registry.Register("settings/app", &composer.AppSettingsComposer{BaseComposer: composer.BaseComposer{ScreenID: "app_settings"}})
	registry.Register("settings/subscription", &composer.SubscriptionComposer{BaseComposer: composer.BaseComposer{ScreenID: "subscription"}})
	registry.Register("genre", &composer.GenreComposer{BaseComposer: composer.BaseComposer{ScreenID: "genre"}})
	registry.Register("filter", &composer.FilterComposer{BaseComposer: composer.BaseComposer{ScreenID: "filter"}})
	registry.Register("utility/error", &composer.ErrorComposer{BaseComposer: composer.BaseComposer{ScreenID: "error"}})
	registry.Register("utility/loading", &composer.LoadingComposer{BaseComposer: composer.BaseComposer{ScreenID: "loading"}})
	registry.Register("utility/empty", &composer.EmptyComposer{BaseComposer: composer.BaseComposer{ScreenID: "empty"}})

	resolverHandler := handlers.NewScreenResolverHandler(registry)
	v1.GET("/resolve/*path", resolverHandler.Resolve)

	// Keep old cinema for compatibility if needed, or remove

	// SSE real-time updates
	sseHandler := handlers.NewSSEHandler()
	v1.GET("/screen/updates", sseHandler.StreamUpdates)

	adminGroup := router.Group("/admin")
	adminGroup.Use(middleware.AdminAuthMiddleware())
	adminHandler.RegisterRoutes(adminGroup)

	port := env("PORT", "8080")
	srv := &http.Server{
		Addr:         ":" + port,
		Handler:      router,
		ReadTimeout:  10 * time.Second,
		WriteTimeout: 30 * time.Second,
		IdleTimeout:  60 * time.Second,
	}

	go func() {
		slog.Info("SDUI BFF starting", "addr", srv.Addr)
		if err := srv.ListenAndServe(); err != nil && err != http.ErrServerClosed {
			slog.Error("Server failed", "error", err)
			os.Exit(1)
		}
	}()

	quit := make(chan os.Signal, 1)
	signal.Notify(quit, syscall.SIGINT, syscall.SIGTERM)
	<-quit

	shutdownCtx, shutdownCancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer shutdownCancel()
	if err := srv.Shutdown(shutdownCtx); err != nil {
		slog.Error("Forced shutdown", "error", err)
	}
	slog.Info("Server exited cleanly")
}

func env(key, defaultVal string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return defaultVal
}
