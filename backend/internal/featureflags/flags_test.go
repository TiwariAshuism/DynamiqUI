package featureflags_test

import (
	"context"
	"testing"

	"sdui-bff/internal/featureflags"
)

func TestIsEnabled_KnownEnabledFlag(t *testing.T) {
	svc := featureflags.NewService()
	// FlagDownloadsRow is enabled at 100% in defaults
	got := svc.IsEnabled(context.Background(), featureflags.FlagDownloadsRow, "user_1", "android")
	if !got {
		t.Error("FlagDownloadsRow should be enabled at 100%")
	}
}

func TestIsEnabled_DisabledFlag(t *testing.T) {
	svc := featureflags.NewService()
	// FlagContinueWatchingTop is disabled by default
	got := svc.IsEnabled(context.Background(), featureflags.FlagContinueWatchingTop, "user_1", "android")
	if got {
		t.Error("FlagContinueWatchingTop should be disabled by default")
	}
}

func TestIsEnabled_UnknownFlag_ReturnsFalse(t *testing.T) {
	svc := featureflags.NewService()
	got := svc.IsEnabled(context.Background(), featureflags.Flag("completely_unknown_flag"), "user_1", "android")
	if got {
		t.Error("unknown flag should return false (safe default)")
	}
}

func TestOverride_EnablesFlag(t *testing.T) {
	svc := featureflags.NewService()
	// ContinueWatchingTop is disabled by default
	svc.Override(featureflags.FlagContinueWatchingTop, true)
	got := svc.IsEnabled(context.Background(), featureflags.FlagContinueWatchingTop, "user_1", "android")
	if !got {
		t.Error("flag should be enabled after override")
	}
}

func TestOverride_DisablesFlag(t *testing.T) {
	svc := featureflags.NewService()
	svc.Override(featureflags.FlagDownloadsRow, false)
	got := svc.IsEnabled(context.Background(), featureflags.FlagDownloadsRow, "user_1", "android")
	if got {
		t.Error("flag should be disabled after override(false)")
	}
}

func TestRollout_50Pct_SplitsApproximately(t *testing.T) {
	// FlagNewCardDesignV2 is at 50% rollout
	svc := featureflags.NewService()
	enabled := 0
	const total = 1000
	for i := 0; i < total; i++ {
		userID := "user_" + string(rune('A'+i%26)) + string(rune('0'+i%10))
		if svc.IsEnabled(context.Background(), featureflags.FlagNewCardDesignV2, userID, "android") {
			enabled++
		}
	}
	// Expect roughly 40–60% enabled for a 50% rollout across 1000 users
	pct := float64(enabled) / float64(total) * 100
	if pct < 30 || pct > 70 {
		t.Errorf("50%% rollout across %d users: got %.1f%%, expected 30-70%%", total, pct)
	}
}

func TestStableHash_SameUserAlwaysSameBucket(t *testing.T) {
	// The rollout must be deterministic — same user always gets same result
	svc := featureflags.NewService()
	userID := "stable_user_abc"
	first := svc.IsEnabled(context.Background(), featureflags.FlagNewCardDesignV2, userID, "android")
	for i := 0; i < 100; i++ {
		got := svc.IsEnabled(context.Background(), featureflags.FlagNewCardDesignV2, userID, "android")
		if got != first {
			t.Errorf("rollout must be stable: got %v on iteration %d, expected %v", got, i, first)
		}
	}
}

func TestEnabledFlagsForUser_ReturnsAllFlags(t *testing.T) {
	svc := featureflags.NewService()
	flags := svc.EnabledFlagsForUser(context.Background(), "user_1", "android")
	if len(flags) == 0 {
		t.Error("EnabledFlagsForUser must return at least one flag")
	}
	// FlagDownloadsRow must be present (enabled at 100%)
	val, ok := flags[featureflags.FlagDownloadsRow]
	if !ok {
		t.Error("FlagDownloadsRow must be present in result map")
	}
	if !val {
		t.Error("FlagDownloadsRow must be enabled for all users")
	}
}
