package middleware

import (
	"log/slog"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"time"

	"github.com/gin-gonic/gin"
)

const (
	CurrentSchemaVersion = "2.1.0"
	MinSupportedVersion  = "1.0.0"
)

// SchemaVersionNegotiator validates the client's schema version and decides:
// - If client version < MinSupportedVersion → 410 Gone (client must update)
// - If client version is unknown/missing → allow with warning (graceful degradation)
// - If client version < CurrentSchemaVersion → respond with current (client gets new features safely)
// - If client version == CurrentSchemaVersion → normal flow
//
// The server ALWAYS responds with CurrentSchemaVersion.
// Backward compat is the server's responsibility (additive-only schema changes).
func SchemaVersionNegotiator() gin.HandlerFunc {
	return func(c *gin.Context) {
		clientVersion := c.GetHeader("X-Schema-Version")

		if clientVersion == "" {
			// No version header — old client, allow through with degraded response flag
			c.Set("schema_degraded", true)
			c.Next()
			return
		}

		cmp, err := compareVersions(clientVersion, MinSupportedVersion)
		if err != nil {
			// Unparseable version — don't block
			slog.Warn("Unparseable X-Schema-Version", "value", clientVersion)
			c.Next()
			return
		}

		if cmp < 0 {
			// Client is below minimum supported version
			c.JSON(http.StatusGone, gin.H{
				"error":            "client_schema_version_unsupported",
				"min_version":      MinSupportedVersion,
				"current_version":  CurrentSchemaVersion,
				"message":          "Please update the app to continue.",
			})
			c.Abort()
			return
		}

		// Track version mismatch for observability (client is behind but supported)
		cmpCurrent, _ := compareVersions(clientVersion, CurrentSchemaVersion)
		if cmpCurrent < 0 {
			slog.Info("Client schema behind current",
				"client", clientVersion,
				"current", CurrentSchemaVersion,
			)
		}

		c.Set("client_schema_version", clientVersion)
		c.Next()
	}
}

// compareVersions returns:
//
//	-1 if a < b
//	 0 if a == b
//	+1 if a > b
func compareVersions(a, b string) (int, error) {
	aParts, err := parseVersion(a)
	if err != nil {
		return 0, err
	}
	bParts, err := parseVersion(b)
	if err != nil {
		return 0, err
	}

	for i := 0; i < 3; i++ {
		if aParts[i] < bParts[i] {
			return -1, nil
		}
		if aParts[i] > bParts[i] {
			return 1, nil
		}
	}
	return 0, nil
}

func parseVersion(v string) ([3]int, error) {
	parts := strings.SplitN(v, ".", 3)
	var result [3]int
	for i := 0; i < 3 && i < len(parts); i++ {
		n, err := strconv.Atoi(parts[i])
		if err != nil {
			return result, err
		}
		result[i] = n
	}
	return result, nil
}

// RateLimiter is a simple token-bucket rate limiter per user ID.
// In production: use a Redis-backed distributed rate limiter.
func RateLimiter(requestsPerMinute int) gin.HandlerFunc {
	type bucket struct {
		tokens   float64
		lastTime int64 // unix nano
	}
	// In-memory per-user buckets (replace with Redis INCR + EXPIRE in prod)
	var mu sync.RWMutex
	buckets := make(map[string]*bucket)
	rate := float64(requestsPerMinute) / 60.0 // tokens per second

	return func(c *gin.Context) {
		userID := c.GetHeader("X-User-ID")
		if userID == "" {
			c.Next()
			return
		}

		now := time.Now().UnixNano()
		mu.Lock()
		b, ok := buckets[userID]
		if !ok {
			b = &bucket{tokens: float64(requestsPerMinute), lastTime: now}
			buckets[userID] = b
		}

		// Refill tokens based on elapsed time
		elapsed := float64(now-b.lastTime) / 1e9
		b.tokens = min(float64(requestsPerMinute), b.tokens+elapsed*rate)
		b.lastTime = now

		if b.tokens < 1.0 {
			mu.Unlock()
			c.Header("Retry-After", "1")
			c.JSON(http.StatusTooManyRequests, gin.H{
				"error":   "rate_limit_exceeded",
				"message": "Too many requests. Please slow down.",
			})
			c.Abort()
			return
		}

		b.tokens -= 1.0
		mu.Unlock()
		c.Next()
	}
}

func min(a, b float64) float64 {
	if a < b {
		return a
	}
	return b
}
