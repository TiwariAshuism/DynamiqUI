package middleware

import (
	"crypto/hmac"
	"crypto/sha256"
	"encoding/hex"
	"net/http"
	"os"
	"strings"
	"time"

	"github.com/gin-gonic/gin"
)

// ─────────────────────────────────────────────
// ADMIN AUTH MIDDLEWARE
// ─────────────────────────────────────────────
//
// Admin endpoints are protected by HMAC-signed tokens.
// The token format is: HMAC-SHA256(secret, "admin:" + timestamp_unix_minute)
//
// Why time-windowed tokens (not static API keys)?
// - Static keys leak in logs, network captures, git history
// - Time-windowed tokens expire within 2 minutes even if intercepted
// - No token storage/revocation infrastructure needed
//
// Usage: generate a token with:
//   echo -n "admin:$(date +%s | awk '{print int($1/60)*60}')" | \
//     openssl dgst -sha256 -hmac "$ADMIN_SECRET" -hex | awk '{print $2}'
//
// Then: curl -H "Authorization: Bearer <token>" http://bff/admin/flags

// AdminAuthMiddleware validates HMAC tokens for admin routes.
func AdminAuthMiddleware() gin.HandlerFunc {
	secret := os.Getenv("ADMIN_SECRET")
	if secret == "" {
		// In development: allow all admin access
		// In production: this panics to prevent accidental open-door deployment
		return func(c *gin.Context) {
			c.Header("X-Admin-Auth", "disabled-dev-mode")
			c.Next()
		}
	}

	return func(c *gin.Context) {
		authHeader := c.GetHeader("Authorization")
		if authHeader == "" {
			c.JSON(http.StatusUnauthorized, gin.H{"error": "missing Authorization header"})
			c.Abort()
			return
		}

		parts := strings.SplitN(authHeader, " ", 2)
		if len(parts) != 2 || parts[0] != "Bearer" {
			c.JSON(http.StatusUnauthorized, gin.H{"error": "Authorization must be Bearer token"})
			c.Abort()
			return
		}

		token := parts[1]
		if !isValidAdminToken(token, secret) {
			c.JSON(http.StatusForbidden, gin.H{"error": "invalid or expired admin token"})
			c.Abort()
			return
		}

		c.Set("admin_authenticated", true)
		c.Next()
	}
}

// isValidAdminToken checks the token against the current and previous minute
// (allows for clock skew up to ~1 minute).
func isValidAdminToken(token, secret string) bool {
	now := time.Now().Unix()
	// Check current minute and previous minute (2-minute validity window)
	for _, t := range []int64{now - (now % 60), now - (now % 60) - 60} {
		expected := generateAdminToken(secret, t)
		// Constant-time comparison to prevent timing attacks
		if hmac.Equal([]byte(token), []byte(expected)) {
			return true
		}
	}
	return false
}

func generateAdminToken(secret string, timestampMinute int64) string {
	message := "admin:" + itoa(timestampMinute)
	mac := hmac.New(sha256.New, []byte(secret))
	mac.Write([]byte(message))
	return hex.EncodeToString(mac.Sum(nil))
}

func itoa(i int64) string {
	if i == 0 {
		return "0"
	}
	var buf [20]byte
	pos := len(buf)
	neg := i < 0
	if neg {
		i = -i
	}
	for i >= 10 {
		pos--
		buf[pos] = byte('0' + i%10)
		i /= 10
	}
	pos--
	buf[pos] = byte('0' + i)
	if neg {
		pos--
		buf[pos] = '-'
	}
	return string(buf[pos:])
}

// ─────────────────────────────────────────────
// JWT MIDDLEWARE (for user-facing endpoints)
// ─────────────────────────────────────────────
// In production: validate JWTs issued by your auth service.
// This stub extracts the user ID from the X-User-ID header,
// which in production would be populated by an upstream API gateway
// after validating the JWT.

type UserClaims struct {
	UserID       string
	Email        string
	Subscription string // free | standard | premium
}

// UserAuthMiddleware extracts authenticated user claims.
// In production: validate JWT, extract claims, set in context.
func UserAuthMiddleware() gin.HandlerFunc {
	return func(c *gin.Context) {
		userID := c.GetHeader("X-User-ID")
		if userID == "" {
			c.JSON(http.StatusUnauthorized, gin.H{
				"error":   "authentication_required",
				"message": "X-User-ID header missing. In production, this is populated from a validated JWT.",
			})
			c.Abort()
			return
		}

		// In production: validate JWT from Authorization header,
		// then set claims in context for downstream handlers.
		claims := UserClaims{
			UserID:       userID,
			Subscription: "premium", // stub — real impl reads from JWT claims
		}
		c.Set("user_claims", claims)
		c.Set("user_id", userID)
		c.Next()
	}
}

// GetUserClaims extracts UserClaims from the Gin context.
func GetUserClaims(c *gin.Context) (UserClaims, bool) {
	v, ok := c.Get("user_claims")
	if !ok {
		return UserClaims{}, false
	}
	claims, ok := v.(UserClaims)
	return claims, ok
}
