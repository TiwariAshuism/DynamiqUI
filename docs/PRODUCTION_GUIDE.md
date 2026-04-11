# Production Engineering Guide: SDUI System

## 1. Personalization Layer

### How Backend Changes UI Per User

The BFF applies personalization in `UIComposer.ComposeHomeScreen`:

```
Request → UserProfile → ABGroup assignment → Section selection → Component props
```

**Three personalization axes:**

| Axis | Mechanism | Example |
|------|-----------|---------|
| Content ranking | Recommendation scores | Top picks sorted by model score |
| Layout selection | Feature flags + user tier | Premium users see 4K badge |
| Component variant | A/B experiment groups | Hero banner style A vs B |

### Recommendation System Integration

```go
// RecommendationService plugs into the composer:
// 1. Gets user embedding from ML platform (real-time)
// 2. Calls ANN index (e.g., Faiss/ScaNN) for candidate retrieval
// 3. Applies re-ranking model (business rules + diversity)
// Returns: []RecommendationRow with scored, ordered items

// The UI Composer takes rows as-is and renders them as horizontal_carousel sections
// ML team owns the ordering; BFF team owns the rendering contract
```

### A/B Testing Support

```go
// In UIComposer.ComposeHomeScreen:
heroVariant := "control"
if v, ok := res.user.ABGroups["hero_banner_experiment"]; ok {
    heroVariant = v
}

// Variants affect:
// - Layout (variant_b adds match score badge)
// - Component props (different CTA copy, colors)
// - Section order (test "Continue Watching" at top vs below hero)

// Experiment assignment: done in UserService, not in BFF
// BFF is a dumb renderer of whatever variant the user is assigned to
// This keeps experiment logic centralized and auditable
```

**Key design principle:** Experiments happen at the data/assignment layer,
not in the rendering layer. The BFF doesn't make A/B decisions — it reads them.

---

## 2. Performance Considerations

### Caching Strategy

```
                  ┌─────────────────────────────────────┐
                  │           CDN (CloudFront)            │
                  │   Cache-Control: private, max-age=300 │
                  │   Vary: X-User-ID, X-Platform         │
                  └──────────────────┬──────────────────┘
                                     │ miss
                  ┌──────────────────▼──────────────────┐
                  │           BFF Redis Cache             │
                  │   Key: screen:home:{userId}:{abGroup} │
                  │   TTL: 300s (matches response TTL)    │
                  └──────────────────┬──────────────────┘
                                     │ miss
                  ┌──────────────────▼──────────────────┐
                  │        Downstream Services            │
                  │   Content: Redis + 60s TTL           │
                  │   Recommendations: 10min TTL         │
                  └─────────────────────────────────────┘
```

**Android-side caching (SDUICache):**
- LRU in-memory cache (20 screens max)
- TTL from `ttl_seconds` in response envelope
- Raw JSON cached (not parsed model) — avoids re-fetching when deserialization updates ship

### Lazy Loading / Pagination

```kotlin
// ListProps carries pagination state:
// "paginated": true
// "next_page_url": "/v1/recommendations/scifi?page=2"

// Android: PaginationTrigger composable fires api_call action
// when the last item scrolls into view (LazyList + derivedStateOf)

// Go: Paginated endpoints return the same UIComponent schema
// Client appends new children to existing list state
```

### Payload Size Reduction

```go
// 1. Field omission: all optional fields use `omitempty` in Go structs
//    A text component is ~120 bytes, not 500+ bytes of nulls

// 2. Component deduplication:
//    If 10 cards share identical CardProps, server can send
//    a "card_template_id" reference and a template registry
//    Client resolves templates before rendering

// 3. Image URL patterns:
//    Instead of full URL per image, use template:
//    "url_template": "https://cdn.example.com/thumbnails/{id}.jpg"
//    Saves ~50 bytes per item in a 20-item row

// 4. gzip compression:
//    Gin enables gzip middleware → typically 70-80% size reduction on JSON

// Benchmark targets:
//   Home screen JSON (gzipped): < 15KB
//   Cold parse + first frame: < 100ms on mid-range device
```

### Image Optimization

```kotlin
// Coil handles:
// 1. Automatic format selection: WebP if supported (50% smaller than JPEG)
// 2. Request coalescing: multiple requests for same URL → 1 network call
// 3. Memory cache: LRU with configurable size
// 4. Disk cache: persists across cold starts
// 5. BlurHash placeholder: low-fidelity preview while loading

// BFF CDN configuration:
// - Serve WebP to clients that send Accept: image/webp
// - Resize images at CDN level based on ?w= query param
// - thumbnails: 300x450 for portrait cards
// - backdrops: 800x450 for hero banners on phones
```

---

## 3. Schema Versioning Strategy

### Semantic Versioning for Schemas

```
schema_version: MAJOR.MINOR.PATCH

MAJOR: Breaking changes (component type removed, required field added)
MINOR: New component types, new optional fields
PATCH: Bug fixes, documentation

Client behavior by version mismatch:
  client_schema < server_schema: render known components, skip unknown ones (graceful degradation)
  client_schema > server_schema: impossible (client can't be newer than server in SDUI model)
```

### Component-Level Versioning

```json
{
  "type": "card",
  "version": 2,
  "props": { ... }
}
```

```kotlin
// Android renderer checks version:
fun CardComponent(component: UIComponent, ...) {
    when (component.version) {
        1 -> CardV1(component, ...)
        2 -> CardV2(component, ...)   // new layout
        else -> CardV1(component, ...) // unknown future version → fallback to last known
    }
}
```

### Backward Compatibility Contract

| Rule | Implementation |
|------|----------------|
| Never remove a `type` | Deprecate in schema → keep renderer for 2+ major versions |
| Never add required props | All new props have default values |
| Unknown types render nothing | `ComponentRegistry.get()` returns no-op for unknown types |
| Fallback components | Every complex component can specify a `fallback` child |
| `ignoreUnknownKeys = true` | kotlinx.serialization never throws on new JSON fields |

---

## 4. Observability & Logging

### BFF Structured Logging (Go)

```go
// Every request logs:
slog.Info("request",
    "method", c.Request.Method,
    "path", c.Request.URL.Path,
    "status", c.Writer.Status(),
    "latency_ms", latency.Milliseconds(),
    "user_id", c.GetHeader("X-User-ID"),
    "request_id", c.GetString("request_id"),
    "ab_experiment", screen.Metadata.ABExperiment,
    "sections_count", len(screen.Screen.Children),
)
```

### Android Analytics

```kotlin
// Every component impression fires:
analyticsLogger.logImpression(
    componentId = component.id,
    componentName = component.analytics?.componentName ?: component.type,
    contentId = component.analytics?.contentId,
)

// Batched and sent every 30s or on app background
// Allows Netflix-style "what did users actually see?" analysis
```

### Error Handling for Invalid UI JSON

```kotlin
// 3-tier error handling:

// Tier 1: Component level — fallback component
// Unknown/malformed component → render fallback or nothing
// User sees a placeholder instead of a crash

// Tier 2: Section level — section omitted
// If a section's list is unparseable → section header shown, list empty
// User sees the app with some content

// Tier 3: Screen level — error state UI
sealed class ScreenUiState {
    data class Error(val message: String, val retryable: Boolean) : ScreenUiState()
}
// User sees a retry button with static fallback content
```

---

## 5. Feature Flags Integration

```go
// In UIComposer, feature flags gate entire sections:
if user.HasFeatureFlag("downloads_row_enabled") {
    sections = append(sections, buildDownloadsSection(userDownloads))
}

// In component Visibility:
{
    "visibility": {
        "feature_flag": "new_card_design_v2",
        "platforms": ["android"],
        "min_version": "5.0.0"
    }
}

// Client evaluates visibility BEFORE rendering
// → Zero server round-trips for flag-gated components
// → Flag state baked into response at composition time
//    (server-side evaluation = no client flag SDK needed)
```

---

## 6. Project Structure Summary

```
sdui-bff/                          # Go BFF
├── main.go
├── handlers/
│   └── screen_handler.go          # HTTP layer: validates request, calls composer
├── middleware/
│   └── middleware.go              # RequestID, logging, auth
├── composer/
│   └── ui_composer.go             # Core: parallel fetch + UI tree assembly
├── services/
│   └── services.go                # User, Content, Recommendation interfaces + mocks
├── models/
│   ├── ui_schema.go               # UIComponent, all Props, UIAction types
│   └── domain.go                  # Internal domain models
└── go.mod

android/                           # Kotlin + Compose
├── models/
│   └── UIModels.kt                # Data classes matching JSON schema
├── parser/
│   └── SDUIParser.kt              # kotlinx.serialization + ParseResult
├── renderer/
│   ├── ComponentRegistry.kt       # type → Composable mapping
│   ├── SDUIRenderer.kt            # Recursive render engine + all components
│   └── ActionHandler.kt           # navigate / api_call / deep_link dispatch
├── HomeViewModel.kt               # ViewModel + Repository + Cache + API
└── util/
    └── VisibilityEvaluator.kt     # Platform/tier/flag visibility checks
```
