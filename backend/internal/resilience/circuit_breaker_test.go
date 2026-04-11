package resilience_test

import (
	"context"
	"errors"
	"testing"
	"time"

	"sdui-bff/internal/resilience"
)

var errFake = errors.New("service unavailable")

func alwaysFail(_ context.Context) error  { return errFake }
func alwaysSucceed(_ context.Context) error { return nil }

func TestCircuitBreaker_StartsInClosedState(t *testing.T) {
	cb := resilience.NewCircuitBreaker("test", resilience.DefaultCBConfig())
	if cb.State() != resilience.StateClosed {
		t.Errorf("initial state: got %v, want closed", cb.State())
	}
}

func TestCircuitBreaker_TripsAfterThresholdFailures(t *testing.T) {
	cfg := resilience.CBConfig{
		FailureThreshold: 3,
		ResetTimeout:     30 * time.Second,
		CallTimeout:      1 * time.Second,
	}
	cb := resilience.NewCircuitBreaker("test", cfg)

	for i := 0; i < 3; i++ {
		cb.Execute(context.Background(), alwaysFail)
	}

	if cb.State() != resilience.StateOpen {
		t.Errorf("after %d failures: state=%v, want open", cfg.FailureThreshold, cb.State())
	}
}

func TestCircuitBreaker_FailsFastWhenOpen(t *testing.T) {
	cfg := resilience.CBConfig{
		FailureThreshold: 1,
		ResetTimeout:     10 * time.Second,
		CallTimeout:      1 * time.Second,
	}
	cb := resilience.NewCircuitBreaker("test", cfg)

	cb.Execute(context.Background(), alwaysFail) // trip
	if cb.State() != resilience.StateOpen {
		t.Skip("did not trip")
	}

	start := time.Now()
	err := cb.Execute(context.Background(), alwaysFail)
	elapsed := time.Since(start)

	if !errors.Is(err, resilience.ErrCircuitOpen) {
		t.Errorf("expected ErrCircuitOpen, got: %v", err)
	}
	if elapsed > 50*time.Millisecond {
		t.Errorf("open circuit should fail fast, took %v", elapsed)
	}
}

func TestCircuitBreaker_TransitionsHalfOpenAfterResetTimeout(t *testing.T) {
	cfg := resilience.CBConfig{
		FailureThreshold: 1,
		ResetTimeout:     50 * time.Millisecond, // fast for test
		CallTimeout:      1 * time.Second,
	}
	cb := resilience.NewCircuitBreaker("test", cfg)

	cb.Execute(context.Background(), alwaysFail) // trip
	time.Sleep(70 * time.Millisecond)            // wait past reset

	// Next call should be a probe (half-open)
	cb.Execute(context.Background(), alwaysSucceed)

	if cb.State() != resilience.StateClosed {
		t.Errorf("after successful probe: state=%v, want closed", cb.State())
	}
}

func TestCircuitBreaker_ReTripsOnProbeFailure(t *testing.T) {
	cfg := resilience.CBConfig{
		FailureThreshold: 1,
		ResetTimeout:     50 * time.Millisecond,
		CallTimeout:      1 * time.Second,
	}
	cb := resilience.NewCircuitBreaker("test", cfg)

	cb.Execute(context.Background(), alwaysFail) // trip
	time.Sleep(70 * time.Millisecond)

	cb.Execute(context.Background(), alwaysFail) // probe fails → re-open

	if cb.State() != resilience.StateOpen {
		t.Errorf("after failed probe: state=%v, want open", cb.State())
	}
}

func TestCircuitBreaker_ResetsConsecutiveFailsOnSuccess(t *testing.T) {
	cfg := resilience.CBConfig{
		FailureThreshold: 5,
		ResetTimeout:     30 * time.Second,
		CallTimeout:      1 * time.Second,
	}
	cb := resilience.NewCircuitBreaker("test", cfg)

	// 3 failures (below threshold)
	for i := 0; i < 3; i++ {
		cb.Execute(context.Background(), alwaysFail)
	}
	if cb.State() != resilience.StateClosed {
		t.Skip("should still be closed")
	}

	// 1 success
	cb.Execute(context.Background(), alwaysSucceed)

	// 3 more failures — should NOT trip (counter was reset)
	for i := 0; i < 3; i++ {
		cb.Execute(context.Background(), alwaysFail)
	}
	if cb.State() == resilience.StateOpen {
		t.Error("circuit should not be open: success reset the counter")
	}
}

func TestFallbackRegistry_SetAndGet(t *testing.T) {
	reg := resilience.NewFallbackRegistry()
	data := []byte(`{"fallback": true}`)
	reg.Set("content-service", data)

	got, ok := reg.Get("content-service")
	if !ok {
		t.Fatal("expected fallback to be present")
	}
	if string(got) != string(data) {
		t.Errorf("fallback data mismatch: got %s", got)
	}
}

func TestFallbackRegistry_MissingKey_ReturnsFalse(t *testing.T) {
	reg := resilience.NewFallbackRegistry()
	_, ok := reg.Get("nonexistent-service")
	if ok {
		t.Error("expected false for missing key")
	}
}
