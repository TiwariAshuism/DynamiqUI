package cache

import (
	"context"
	"crypto/md5"
	"encoding/json"
	"fmt"
	"log/slog"
	"time"

	"github.com/redis/go-redis/v9"
)

// ─────────────────────────────────────────────
// INTERFACE — swappable between Redis and in-memory
// ─────────────────────────────────────────────

type ScreenCache interface {
	Get(ctx context.Context, key string) ([]byte, error)
	Set(ctx context.Context, key string, value []byte, ttl time.Duration) error
	Invalidate(ctx context.Context, key string) error
	InvalidateByPattern(ctx context.Context, pattern string) error
}

// ErrCacheMiss is returned when a key is not found.
var ErrCacheMiss = fmt.Errorf("cache miss")

// ─────────────────────────────────────────────
// REDIS IMPLEMENTATION
// ─────────────────────────────────────────────

type redisCache struct {
	client    *redis.Client
	keyPrefix string
}

func NewRedisCache(addr, password string, db int) ScreenCache {
	client := redis.NewClient(&redis.Options{
		Addr:         addr,
		Password:     password,
		DB:           db,
		DialTimeout:  2 * time.Second,
		ReadTimeout:  1 * time.Second,
		WriteTimeout: 1 * time.Second,
		PoolSize:     20,
		MinIdleConns: 5,
	})
	return &redisCache{client: client, keyPrefix: "sdui:screen:"}
}

func (r *redisCache) Get(ctx context.Context, key string) ([]byte, error) {
	val, err := r.client.Get(ctx, r.keyPrefix+key).Bytes()
	if err == redis.Nil {
		return nil, ErrCacheMiss
	}
	if err != nil {
		slog.Warn("Redis GET failed", "key", key, "error", err)
		return nil, err
	}
	return val, nil
}

func (r *redisCache) Set(ctx context.Context, key string, value []byte, ttl time.Duration) error {
	if err := r.client.Set(ctx, r.keyPrefix+key, value, ttl).Err(); err != nil {
		slog.Warn("Redis SET failed", "key", key, "error", err)
		return err
	}
	return nil
}

func (r *redisCache) Invalidate(ctx context.Context, key string) error {
	return r.client.Del(ctx, r.keyPrefix+key).Err()
}

// InvalidateByPattern deletes all keys matching a glob pattern.
// Use with caution — SCAN-based, not O(1). Rate-limit callers.
// Example: pattern="home:user_xyz:*" clears all AB variants for a user.
func (r *redisCache) InvalidateByPattern(ctx context.Context, pattern string) error {
	fullPattern := r.keyPrefix + pattern
	var cursor uint64
	var deleted int64
	for {
		keys, nextCursor, err := r.client.Scan(ctx, cursor, fullPattern, 100).Result()
		if err != nil {
			return fmt.Errorf("scan: %w", err)
		}
		if len(keys) > 0 {
			n, err := r.client.Del(ctx, keys...).Result()
			if err != nil {
				return fmt.Errorf("del: %w", err)
			}
			deleted += n
		}
		cursor = nextCursor
		if cursor == 0 {
			break
		}
	}
	slog.Info("Cache invalidation complete", "pattern", pattern, "deleted", deleted)
	return nil
}

// ─────────────────────────────────────────────
// IN-MEMORY FALLBACK (for local dev / tests)
// ─────────────────────────────────────────────

type memEntry struct {
	value     []byte
	expiresAt time.Time
}

type inMemoryCache struct {
	data map[string]memEntry
}

func NewInMemoryCache() ScreenCache {
	return &inMemoryCache{data: make(map[string]memEntry)}
}

func (m *inMemoryCache) Get(_ context.Context, key string) ([]byte, error) {
	entry, ok := m.data[key]
	if !ok || time.Now().After(entry.expiresAt) {
		delete(m.data, key)
		return nil, ErrCacheMiss
	}
	return entry.value, nil
}

func (m *inMemoryCache) Set(_ context.Context, key string, value []byte, ttl time.Duration) error {
	m.data[key] = memEntry{value: value, expiresAt: time.Now().Add(ttl)}
	return nil
}

func (m *inMemoryCache) Invalidate(_ context.Context, key string) error {
	delete(m.data, key); return nil
}

func (m *inMemoryCache) InvalidateByPattern(_ context.Context, pattern string) error {
	// Simple prefix match for in-memory
	for k := range m.data {
		if matchesGlob(k, pattern) {
			delete(m.data, k)
		}
	}
	return nil
}

func matchesGlob(s, pattern string) bool {
	if len(pattern) == 0 {
		return len(s) == 0
	}
	if pattern[len(pattern)-1] == '*' {
		return len(s) >= len(pattern)-1 && s[:len(pattern)-1] == pattern[:len(pattern)-1]
	}
	return s == pattern
}

// ─────────────────────────────────────────────
// CACHE LAYER: wraps UIComposer with caching
// ─────────────────────────────────────────────

// CachingComposer wraps the UIComposer with a read-through cache.
// Cache key = deterministic hash of (userId + abVariant + platform).
// Cache miss → compose → serialize → store → return.
// Cache hit → deserialize → return (no downstream calls).
type CachingComposer struct {
	inner interface {
		ComposeHomeScreen(ctx context.Context, req ScreenRequest) (*ScreenResponse, error)
	}
	cache ScreenCache
}

// ScreenRequest and ScreenResponse are re-exported here to avoid import cycle.
// In practice these live in the composer package.
type ScreenRequest = interface{}
type ScreenResponse = interface{}

func NewCachingComposer(inner interface {
	ComposeHomeScreen(ctx context.Context, req ScreenRequest) (*ScreenResponse, error)
}, cache ScreenCache) *CachingComposer {
	return &CachingComposer{inner: inner, cache: cache}
}

// CacheKey returns a deterministic, collision-resistant cache key.
// We include the user's AB group so A/B variants are cached independently.
func CacheKey(userID, platform, abVariant string) string {
	raw := fmt.Sprintf("home:%s:%s:%s", userID, platform, abVariant)
	hash := md5.Sum([]byte(raw))
	return fmt.Sprintf("%x", hash[:8]) // 16-char hex prefix for key brevity
}

// ─────────────────────────────────────────────
// CACHE WARMING
// ─────────────────────────────────────────────

// WarmupRequest is a request used to pre-populate the cache for a user.
type WarmupRequest struct {
	UserID    string
	Platform  string
	ABVariant string
}

// WarmCache pre-computes and stores screens for a batch of users.
// Triggered by: user login, push notification open, background refresh.
func WarmCache(
	ctx context.Context,
	requests []WarmupRequest,
	cache ScreenCache,
	composeFn func(ctx context.Context, userID, platform string) ([]byte, error),
) {
	for _, req := range requests {
		key := CacheKey(req.UserID, req.Platform, req.ABVariant)
		// Skip if already cached
		if _, err := cache.Get(ctx, key); err == nil {
			continue
		}
		data, err := composeFn(ctx, req.UserID, req.Platform)
		if err != nil {
			slog.Warn("Cache warmup failed", "user_id", req.UserID, "error", err)
			continue
		}
		if err := cache.Set(ctx, key, data, 5*time.Minute); err != nil {
			slog.Warn("Cache warmup write failed", "user_id", req.UserID, "error", err)
		}
	}
}

// ─────────────────────────────────────────────
// CACHE INVALIDATION EVENTS
// ─────────────────────────────────────────────

// InvalidateEvent represents a cache-busting event from an upstream service.
// In production: consumed from a Kafka/Pub-Sub topic.
type InvalidateEvent struct {
	Type    string // "user_updated" | "content_updated" | "ab_experiment_changed"
	UserID  string `json:",omitempty"`
	Pattern string `json:",omitempty"` // glob pattern for pattern-based invalidation
}

// HandleInvalidationEvent processes an invalidation event.
func HandleInvalidationEvent(ctx context.Context, event InvalidateEvent, cache ScreenCache) error {
	switch event.Type {
	case "user_updated":
		// Clear all screen variants for this user
		return cache.InvalidateByPattern(ctx, fmt.Sprintf("*%s*", event.UserID))
	case "ab_experiment_changed":
		// Clear everything — all user variants may be affected
		return cache.InvalidateByPattern(ctx, "home:*")
	case "content_updated":
		// Targeted invalidation — content change affects trending/rec rows
		// In practice: clear a subset of users who have this content in their screen
		slog.Info("Content updated — selective invalidation", "pattern", event.Pattern)
		if event.Pattern != "" {
			return cache.InvalidateByPattern(ctx, event.Pattern)
		}
		return nil
	default:
		slog.Warn("Unknown invalidation event type", "type", event.Type)
		return nil
	}
}

// Ensure memEntry is serializable for future persistence
var _ = json.Marshal
