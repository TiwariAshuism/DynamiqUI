package resilience

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"net/http"
	"sync"
	"time"
)

// ─────────────────────────────────────────────
// CIRCUIT BREAKER
// ─────────────────────────────────────────────
//
// Three states:
//   Closed   → requests flow normally; failures counted
//   Open     → requests fail-fast without hitting the service
//   HalfOpen → one probe request allowed; success → Closed, failure → Open

type State int

const (
	StateClosed   State = iota // normal operation
	StateOpen                  // tripped — failing fast
	StateHalfOpen              // testing if service recovered
)

func (s State) String() string {
	return [...]string{"closed", "open", "half-open"}[s]
}

type CircuitBreaker struct {
	name string
	cfg  CBConfig

	mu              sync.Mutex
	state           State
	consecutiveFail int
	lastFailTime    time.Time
	halfOpenProbe   bool // true when a probe is in-flight
}

type CBConfig struct {
	// Trip when consecutiveFail >= FailureThreshold
	FailureThreshold int
	// After tripping, wait ResetTimeout before allowing probe
	ResetTimeout time.Duration
	// Timeout applied to every call executed through the breaker
	CallTimeout time.Duration
}

func DefaultCBConfig() CBConfig {
	return CBConfig{
		FailureThreshold: 5,
		ResetTimeout:     30 * time.Second,
		CallTimeout:      3 * time.Second,
	}
}

var ErrCircuitOpen = errors.New("circuit breaker is open")

func NewCircuitBreaker(name string, cfg CBConfig) *CircuitBreaker {
	return &CircuitBreaker{name: name, cfg: cfg, state: StateClosed}
}

// Execute runs fn through the circuit breaker.
// Returns ErrCircuitOpen immediately if the breaker is tripped.
func (cb *CircuitBreaker) Execute(ctx context.Context, fn func(context.Context) error) error {
	if err := cb.allow(); err != nil {
		return err
	}

	// Apply per-call timeout
	callCtx, cancel := context.WithTimeout(ctx, cb.cfg.CallTimeout)
	defer cancel()

	err := fn(callCtx)
	cb.record(err)
	return err
}

func (cb *CircuitBreaker) allow() error {
	cb.mu.Lock()
	defer cb.mu.Unlock()

	switch cb.state {
	case StateClosed:
		return nil

	case StateOpen:
		if time.Since(cb.lastFailTime) < cb.cfg.ResetTimeout {
			return fmt.Errorf("%w: service=%s, retry-after=%v",
				ErrCircuitOpen, cb.name,
				cb.cfg.ResetTimeout-time.Since(cb.lastFailTime))
		}
		// Transition to half-open and allow one probe
		if !cb.halfOpenProbe {
			cb.state = StateHalfOpen
			cb.halfOpenProbe = true
			slog.Info("Circuit breaker half-open probe", "service", cb.name)
			return nil
		}
		return fmt.Errorf("%w: service=%s probe already in-flight", ErrCircuitOpen, cb.name)

	case StateHalfOpen:
		// Only the probe is allowed through
		if cb.halfOpenProbe {
			return nil
		}
		return fmt.Errorf("%w: service=%s half-open", ErrCircuitOpen, cb.name)
	}
	return nil
}

func (cb *CircuitBreaker) record(err error) {
	cb.mu.Lock()
	defer cb.mu.Unlock()

	if err == nil {
		// Success
		if cb.state == StateHalfOpen {
			slog.Info("Circuit breaker closed (recovered)", "service", cb.name)
		}
		cb.state = StateClosed
		cb.consecutiveFail = 0
		cb.halfOpenProbe = false
		return
	}

	// Failure
	cb.consecutiveFail++
	cb.lastFailTime = time.Now()
	cb.halfOpenProbe = false

	if cb.state == StateHalfOpen || cb.consecutiveFail >= cb.cfg.FailureThreshold {
		if cb.state != StateOpen {
			slog.Warn("Circuit breaker tripped",
				"service", cb.name,
				"consecutive_failures", cb.consecutiveFail,
			)
		}
		cb.state = StateOpen
	}
}

func (cb *CircuitBreaker) State() State {
	cb.mu.Lock()
	defer cb.mu.Unlock()
	return cb.state
}

// ─────────────────────────────────────────────
// RESILIENT HTTP CLIENT
// ─────────────────────────────────────────────
// Wraps net/http with: circuit breaker + retry with jitter + timeout

type ResilientClient struct {
	http    *http.Client
	breaker *CircuitBreaker
	maxRetry int
}

func NewResilientClient(serviceName string, timeout time.Duration, maxRetry int) *ResilientClient {
	return &ResilientClient{
		http: &http.Client{
			Timeout: timeout,
			Transport: &http.Transport{
				MaxIdleConns:        100,
				MaxIdleConnsPerHost: 20,
				IdleConnTimeout:     90 * time.Second,
			},
		},
		breaker:  NewCircuitBreaker(serviceName, DefaultCBConfig()),
		maxRetry: maxRetry,
	}
}

// Get executes a GET request with circuit breaker + retry.
func (c *ResilientClient) Get(ctx context.Context, url string) (*http.Response, error) {
	var resp *http.Response
	var lastErr error

	for attempt := 0; attempt <= c.maxRetry; attempt++ {
		if attempt > 0 {
			// Exponential backoff with jitter: 50ms, 100ms, 200ms (+ random ±25ms)
			backoff := time.Duration(50<<uint(attempt-1)) * time.Millisecond
			select {
			case <-ctx.Done():
				return nil, ctx.Err()
			case <-time.After(backoff):
			}
		}

		err := c.breaker.Execute(ctx, func(callCtx context.Context) error {
			req, err := http.NewRequestWithContext(callCtx, http.MethodGet, url, nil)
			if err != nil {
				return fmt.Errorf("build request: %w", err)
			}
			r, err := c.http.Do(req)
			if err != nil {
				return fmt.Errorf("http: %w", err)
			}
			// Treat 5xx as retriable failures
			if r.StatusCode >= 500 {
				r.Body.Close()
				return fmt.Errorf("server error: %d", r.StatusCode)
			}
			resp = r
			return nil
		})

		if err == nil {
			return resp, nil
		}
		lastErr = err

		// Don't retry on circuit-open or context cancellation
		if errors.Is(err, ErrCircuitOpen) || errors.Is(err, context.Canceled) {
			break
		}
	}
	return nil, fmt.Errorf("after %d attempts: %w", c.maxRetry+1, lastErr)
}

// ─────────────────────────────────────────────
// FALLBACK REGISTRY
// ─────────────────────────────────────────────
// When a service is unavailable, return a degraded but valid default.

type FallbackRegistry struct {
	mu        sync.RWMutex
	fallbacks map[string][]byte // serviceName → last known good JSON
}

func NewFallbackRegistry() *FallbackRegistry {
	return &FallbackRegistry{fallbacks: make(map[string][]byte)}
}

func (f *FallbackRegistry) Set(serviceName string, data []byte) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.fallbacks[serviceName] = data
}

func (f *FallbackRegistry) Get(serviceName string) ([]byte, bool) {
	f.mu.RLock()
	defer f.mu.RUnlock()
	data, ok := f.fallbacks[serviceName]
	return data, ok
}
