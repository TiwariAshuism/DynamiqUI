package featureflags

import (
	"context"
	"encoding/json"
	"log/slog"
	"sync"
	"time"
)

// ─────────────────────────────────────────────
// FLAG DEFINITIONS
// ─────────────────────────────────────────────
// All feature flags are typed constants.
// Adding a flag = add a constant + update defaultFlags.
// Never use raw strings at call sites.

type Flag string

const (
	FlagDownloadsRow        Flag = "downloads_row_enabled"
	FlagNewCardDesignV2     Flag = "new_card_design_v2"
	FlagHeroBannerExperiment Flag = "hero_banner_experiment_enabled"
	FlagMatchScoreBadge     Flag = "match_score_badge"
	FlagContinueWatchingTop Flag = "continue_watching_top"
	FlagUpsellBanner        Flag = "upsell_banner_enabled"
	FlagPaginatedRows       Flag = "paginated_rows_enabled"
)

// ─────────────────────────────────────────────
// FLAG CONFIG (fetched from remote config service)
// ─────────────────────────────────────────────

type FlagConfig struct {
	Flag        Flag     `json:"flag"`
	Enabled     bool     `json:"enabled"`
	// RolloutPct: 0-100. Flag is enabled for users whose hash(userId+flag) % 100 < RolloutPct.
	// 0 = nobody, 100 = everybody, 50 = half of users.
	RolloutPct  int      `json:"rollout_pct"`
	// AllowList: always enabled for these user IDs regardless of rollout.
	AllowList   []string `json:"allow_list,omitempty"`
	// DenyList: always disabled for these user IDs.
	DenyList    []string `json:"deny_list,omitempty"`
	// Platforms: if non-empty, flag only applies to listed platforms.
	Platforms   []string `json:"platforms,omitempty"`
}

// ─────────────────────────────────────────────
// SERVICE
// ─────────────────────────────────────────────

type Service struct {
	mu      sync.RWMutex
	flags   map[Flag]FlagConfig
	refreshInterval time.Duration
	// In production: fetched from LaunchDarkly / Statsig / custom config service
}

func NewService() *Service {
	svc := &Service{
		flags:           defaultFlags(),
		refreshInterval: 60 * time.Second,
	}
	return svc
}

// IsEnabled returns true if the given flag is enabled for this user + platform.
func (s *Service) IsEnabled(ctx context.Context, flag Flag, userID, platform string) bool {
	s.mu.RLock()
	cfg, ok := s.flags[flag]
	s.mu.RUnlock()

	if !ok {
		// Unknown flag — safe default is disabled
		return false
	}

	if !cfg.Enabled {
		return false
	}

	// Deny list check
	for _, id := range cfg.DenyList {
		if id == userID {
			return false
		}
	}

	// Allow list check (overrides rollout)
	for _, id := range cfg.AllowList {
		if id == userID {
			return true
		}
	}

	// Platform check
	if len(cfg.Platforms) > 0 {
		found := false
		for _, p := range cfg.Platforms {
			if p == platform {
				found = true
				break
			}
		}
		if !found {
			return false
		}
	}

	// Rollout percentage — stable hash ensures same user always gets same result
	if cfg.RolloutPct < 100 {
		bucket := stableHash(userID, string(flag)) % 100
		return bucket < cfg.RolloutPct
	}

	return true
}

// EnabledFlagsForUser returns the set of all enabled flags for a user.
// Used to bake feature flag state into the SDUI response for client-side visibility checks.
func (s *Service) EnabledFlagsForUser(ctx context.Context, userID, platform string) map[Flag]bool {
	s.mu.RLock()
	defer s.mu.RUnlock()

	result := make(map[Flag]bool, len(s.flags))
	for flag := range s.flags {
		result[flag] = s.IsEnabled(ctx, flag, userID, platform)
	}
	return result
}

// Override sets a flag value at runtime (for testing / ops overrides).
// These overrides are not persisted and are cleared on restart.
func (s *Service) Override(flag Flag, enabled bool) {
	s.mu.Lock()
	defer s.mu.Unlock()

	cfg := s.flags[flag]
	cfg.Enabled = enabled
	cfg.RolloutPct = map[bool]int{true: 100, false: 0}[enabled]
	s.flags[flag] = cfg
	slog.Info("Feature flag overridden", "flag", flag, "enabled", enabled)
}

// Refresh fetches the latest flag configs from remote config.
// In production: call your config service (LaunchDarkly SDK, etc.)
func (s *Service) Refresh(ctx context.Context) error {
	// Stub: In production replace with HTTP call to config service
	newFlags := defaultFlags()

	s.mu.Lock()
	s.flags = newFlags
	s.mu.Unlock()

	slog.Info("Feature flags refreshed", "count", len(newFlags))
	return nil
}

// StartRefreshLoop runs Refresh on the configured interval.
func (s *Service) StartRefreshLoop(ctx context.Context) {
	ticker := time.NewTicker(s.refreshInterval)
	go func() {
		defer ticker.Stop()
		for {
			select {
			case <-ticker.C:
				if err := s.Refresh(ctx); err != nil {
					slog.Warn("Feature flag refresh failed", "error", err)
				}
			case <-ctx.Done():
				return
			}
		}
	}()
}

// ─────────────────────────────────────────────
// DEFAULTS
// ─────────────────────────────────────────────

func defaultFlags() map[Flag]FlagConfig {
	return map[Flag]FlagConfig{
		FlagDownloadsRow: {
			Flag: FlagDownloadsRow, Enabled: true, RolloutPct: 100,
		},
		FlagNewCardDesignV2: {
			Flag: FlagNewCardDesignV2, Enabled: true, RolloutPct: 50, // 50% rollout
		},
		FlagHeroBannerExperiment: {
			Flag: FlagHeroBannerExperiment, Enabled: true, RolloutPct: 100,
		},
		FlagMatchScoreBadge: {
			Flag: FlagMatchScoreBadge, Enabled: true, RolloutPct: 100,
		},
		FlagContinueWatchingTop: {
			Flag: FlagContinueWatchingTop, Enabled: false, RolloutPct: 0,
		},
		FlagUpsellBanner: {
			Flag: FlagUpsellBanner, Enabled: true, RolloutPct: 100,
		},
		FlagPaginatedRows: {
			Flag: FlagPaginatedRows, Enabled: true, RolloutPct: 100,
		},
	}
}

// ─────────────────────────────────────────────
// HASH FUNCTION — stable bucket assignment
// ─────────────────────────────────────────────

func stableHash(userID, flag string) int {
	// FNV-1a — fast, non-cryptographic, excellent avalanche effect
	const (
		prime  = 16777619
		offset = 2166136261
	)
	h := uint32(offset)
	for _, c := range []byte(userID + ":" + flag) {
		h ^= uint32(c)
		h *= prime
	}
	return int(h % 100)
}

// Ensure FlagConfig is JSON serializable (for admin API endpoint)
var _ = json.Marshal
