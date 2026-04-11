# Netflix-Style Server-Driven UI (SDUI) System

A production-grade SDUI system with a Go BFF, Android Kotlin/Compose renderer,
and full test coverage. Built to the same standards as Netflix, Airbnb, and Shopify.

---

## Quick Start

### Backend (Go BFF)

```bash
cd backend
go mod download
go run main.go
# Server starts at :8080

# Test the home endpoint
curl -H "X-User-ID: user_123" \
     -H "X-Platform: android" \
     -H "X-App-Version: 1.0.0" \
     http://localhost:8080/v1/screen/home | jq .
```

### Run Go Tests

```bash
cd backend
go test ./...                    # all tests
go test ./composer/...           # composer unit tests
go test ./resilience/...         # circuit breaker tests
go test ./featureflags/...       # feature flag tests
go test -run TestIntegration ./... # integration tests only
go test -race ./...              # race condition detection
```

### Android

```bash
# In Android Studio or:
./gradlew assembleDebug
./gradlew test                   # unit tests
./gradlew connectedAndroidTest   # instrumented tests
```

---

## Repository Structure

```
sdui/
├── backend/                     ← Go BFF
│   ├── main.go                  ← Entry point, server setup
│   ├── go.mod
│   ├── handlers/
│   │   ├── screen_handler.go    ← HTTP layer: validate → compose → respond
│   │   └── screen_handler_test.go
│   ├── composer/
│   │   ├── ui_composer.go       ← CORE: parallel fan-out + UI tree assembly
│   │   └── ui_composer_test.go
│   ├── models/
│   │   ├── ui_schema.go         ← UIComponent, all Props types, UIAction
│   │   └── domain.go            ← Internal domain models (User, Content, etc.)
│   ├── services/
│   │   └── services.go          ← User/Content/Recommendation interfaces + mocks
│   ├── cache/
│   │   └── cache.go             ← Redis + in-memory cache, cache warming, invalidation
│   ├── resilience/
│   │   ├── circuit_breaker.go   ← Circuit breaker + resilient HTTP client + fallbacks
│   │   └── circuit_breaker_test.go
│   ├── featureflags/
│   │   ├── flags.go             ← Typed flags, rollout %, allow/deny lists, stable hash
│   │   └── flags_test.go
│   ├── middleware/
│   │   ├── middleware.go        ← RequestID, structured logging
│   │   └── schema_version.go   ← Schema version negotiation, rate limiting
│   └── integration_test.go     ← Full-stack: real services, concurrent requests
│
├── android/                     ← Kotlin + Jetpack Compose
│   ├── App.kt                   ← Application + MainActivity + Theme + Previews
│   ├── build.gradle.kts         ← All SDUI dependencies
│   ├── models/
│   │   └── UIModels.kt          ← Data classes matching JSON schema
│   ├── parser/
│   │   ├── SDUIParser.kt        ← kotlinx.serialization, ParseResult monad
│   │   └── SDUIParserTest.kt
│   ├── renderer/
│   │   ├── ComponentRegistry.kt ← type → Composable mapping (open/closed)
│   │   ├── SDUIRenderer.kt      ← Recursive render engine + all base components
│   │   ├── EnhancedRenderers.kt ← Impression-aware + pagination-aware renderers
│   │   └── ActionHandler.kt     ← navigate / api_call / deep_link / share
│   ├── analytics/
│   │   └── ImpressionTracker.kt ← Scroll-aware impressions, debounce, batch logger
│   ├── navigation/
│   │   ├── Navigation.kt        ← Type-safe routes, NavHost, deep links, RouteResolver
│   │   └── RouteResolverTest.kt
│   ├── di/
│   │   └── DIModule.kt          ← Hilt modules: Network, Repository, Analytics
│   ├── ui/
│   │   └── HomeScreen.kt        ← Root Composable: Loading/Error/Success states
│   ├── util/
│   │   ├── VisibilityEvaluator.kt + Test
│   ├── HomeViewModel.kt         ← ViewModel + Repository + Cache + BFFApiService
│   ├── HomeViewModelV2.kt       ← Pagination + tree-surgery + custom actions
│   ├── HomeViewModelTest.kt
│   └── SDUICacheRepositoryTest.kt
│
└── docs/
    ├── ARCHITECTURE.md           ← System architecture + request flow
    ├── PRODUCTION_GUIDE.md       ← Caching, versioning, A/B, feature flags
    └── sample_home_response.json ← Full annotated API response example
```

---

## Key Design Decisions

### Why `props: JsonObject?` instead of a sealed class per component?

A sealed class hierarchy requires the Android app to be updated every time a new
component type is added. With `props: JsonObject`, the server can add `"type": "countdown_timer"`
and old clients silently fall through to the no-op renderer. New clients decode the
typed `CountdownTimerProps` from the raw JSON.

**Extensibility contract**: Add a new component by:
1. Server: new builder function in `composer/ui_composer.go`
2. Android: `ComponentRegistry.register("countdown_timer") { ... }`
Zero other changes needed.

### Why parallel fan-out in the BFF instead of sequential calls?

A sequential user→content→recommendations chain would have latency =
sum of all three service latencies (~300ms). With `sync.WaitGroup` fan-out,
latency = max of the three (~100ms). The BFF is the one place that can exploit
this parallelism — the Android app can't, because it gets one HTTP response.

### Why is the circuit breaker in the BFF but not the Android app?

The BFF calls 3 downstream services per request. A single slow service can
cascade into timeouts across all users. The circuit breaker prevents this by
failing fast and returning a degraded screen (no recommendation rows) instead
of waiting for a timeout on every request.

The Android app only calls the BFF — it sees the degraded response, not the
internal failure. The BFF is the resilience boundary.

### Why cache raw JSON instead of the parsed model?

If we cache the serialized `ScreenResponse` struct and later change the Go struct,
old cached entries may fail to deserialize on the way out. Raw JSON survives
struct evolution — the new code reads new fields from the JSON, old fields
are still present.

### Why `ParseResult<T>` instead of throwing exceptions?

Kotlin's Railway-Oriented Programming pattern (`ParseResult.Success` /
`ParseResult.Failure`) forces callers to handle both paths at compile time.
A parsing failure in one section should not crash the whole screen.

### Why are feature flags evaluated server-side?

Two reasons:
1. No client-side flag SDK needed (reduces app size, no SDK initialization latency)
2. The BFF can render a completely different UI tree per flag state — not just
   hide/show a component, but change the entire section order, props, or layout

---

## Schema Versioning

```
schema_version: MAJOR.MINOR.PATCH

- MAJOR: breaking change (required field added, component type removed)
         → old clients get 410 Gone from SchemaVersionNegotiator middleware
- MINOR: additive change (new optional fields, new component types)
         → old clients render what they know, skip what they don't
- PATCH: bug fix, documentation
```

**Client contract**: `ignoreUnknownKeys = true` in `SDUIParser` means new server
fields never crash old clients. Unknown component types fall through to the no-op
renderer. Every new component that matters carries a `fallback` for old clients.

---

## Analytics Architecture

```
User scrolls past a content card
    ↓
TrackListImpressions (debounce 500ms)
    ↓
ImpressionTracker.track() — deduplicates by component ID
    ↓
AnalyticsBatchLogger.logImpression() — adds to in-memory buffer
    ↓
Every 30s / on app background: flush() → POST /v1/analytics/batch
    ↓
Analytics pipeline → ML recommendation training loop
```

Why 500ms debounce? Fast-scrolling through 10 items in 200ms should not count
as 10 impressions. The debounce ensures the user paused on the item.

Why batch? A home screen with 5 rows × 10 items = 50 potential impressions.
50 individual HTTP calls is wasteful. Batching reduces this to 1-2 calls.

---

## Performance Targets (p95)

| Metric | Target |
|--------|--------|
| BFF response time | < 150ms |
| Android cold parse | < 50ms |
| First Compose frame | < 100ms after parse |
| Home screen JSON (gzipped) | < 15KB |
| Circuit breaker open → fail-fast | < 1ms |

---

## Running with Redis (optional)

```bash
# Start Redis locally
docker run -p 6379:6379 redis:7-alpine

# Set env vars
export REDIS_ADDR=localhost:6379
export REDIS_PASSWORD=
export REDIS_DB=0

# BFF will use Redis cache instead of in-memory
go run main.go
```

---

## Extending the System

### Adding a new component type (end-to-end)

1. **Go model** (`models/ui_schema.go`): Add `MyNewProps` struct
2. **Go builder** (`composer/ui_composer.go`): Add `buildMyNewSection()` function
3. **Go test** (`composer/ui_composer_test.go`): Assert section appears in right conditions
4. **Kotlin model** (`models/UIModels.kt`): Add `MyNewProps` data class
5. **Kotlin renderer** (`renderer/SDUIRenderer.kt`): Add `MyNewComponent()` Composable
6. **Register** (`renderer/ComponentRegistry.kt`): `register("my_new_type") { ... }`
7. **Test** (`parser/SDUIParserTest.kt`): Add round-trip test for new props

Total: ~50 lines of code, zero changes to the rendering engine.

### Adding a new action type

1. **Go model** (`models/ui_schema.go`): Add `MyActionPayload` struct
2. **Kotlin model** (`models/UIModels.kt`): Add `MyActionPayload` data class
3. **Register** (`renderer/ActionHandler.kt`): `handlers["my_action"] = ::handleMyAction`
4. Add `handleMyAction(action: UIAction)` private function

Total: ~20 lines of code.
