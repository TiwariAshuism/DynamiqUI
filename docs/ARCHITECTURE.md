# Netflix-Style Server-Driven UI System

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                            ANDROID CLIENT                                    │
│                                                                              │
│  ┌──────────────┐    ┌───────────────┐    ┌─────────────────────────────┐   │
│  │ViewModel /   │    │  SDUI Engine  │    │    Component Registry       │   │
│  │ Repository   │───▶│   (Parser +   │───▶│  text → Text()             │   │
│  │              │    │   Renderer)   │    │  carousel → LazyRow()      │   │
│  └──────┬───────┘    └───────────────┘    │  grid → LazyVerticalGrid() │   │
│         │                                 │  button → Button()         │   │
│         │ HTTP/JSON                       └─────────────────────────────┘   │
└─────────┼───────────────────────────────────────────────────────────────────┘
          │
          ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                         BFF LAYER  (Go / Gin)                                │
│                                                                              │
│  ┌──────────────────────────────────────────────────────────────────────┐   │
│  │                         API Gateway / Router                          │   │
│  │              GET /v1/screen/home?userId=X&platform=android            │   │
│  └──────────────────────────┬───────────────────────────────────────────┘   │
│                             │                                                │
│  ┌──────────────────────────▼───────────────────────────────────────────┐   │
│  │                       UI Composer Layer                               │   │
│  │                                                                       │   │
│  │  ┌─────────────────┐  ┌─────────────────┐  ┌────────────────────┐   │   │
│  │  │  Section Builder │  │ Component Factory│  │ Personalization    │   │   │
│  │  │  (layout logic)  │  │ (schema builder) │  │ Engine (A/B, flags)│   │   │
│  │  └─────────────────┘  └─────────────────┘  └────────────────────┘   │   │
│  └──────────────────────────┬───────────────────────────────────────────┘   │
│                             │  (parallel fan-out)                            │
│         ┌───────────────────┼───────────────────┐                           │
│         ▼                   ▼                   ▼                           │
│  ┌─────────────┐   ┌─────────────────┐   ┌─────────────────┐               │
│  │   User      │   │   Content       │   │  Recommendation  │               │
│  │   Service   │   │   Service       │   │  Service         │               │
│  └─────────────┘   └─────────────────┘   └─────────────────┘               │
└─────────────────────────────────────────────────────────────────────────────┘
```

## Request Flow (End-to-End)

```
1. App Launch / Screen Load
   Android → GET /v1/screen/home
             Headers: X-User-ID, X-Platform, X-App-Version, X-Schema-Version

2. BFF receives request
   → Extracts user context (userId, device, locale, app version)
   → Initiates parallel calls (goroutines + WaitGroup) to:
       a. UserService.GetProfile(userId)        → user preferences, subscription tier
       b. ContentService.GetTrending()          → top 20 trending items
       c. ContentService.GetContinueWatching()  → user's in-progress items
       d. RecommendationService.GetForUser()    → personalized rows

3. UI Composer assembles sections
   → Applies feature flags (e.g., show/hide "Downloads" row)
   → Applies A/B test variants (hero banner style A vs B)
   → Builds UIScreen JSON schema

4. Response sent to Android (~80-200ms p95)
   → Full UIScreen JSON with components + actions

5. Android renderer
   → Deserializes JSON → UIComponent sealed class hierarchy
   → SDUIRenderer recursively maps components → Composable functions
   → Action system wires up navigation/API calls
   → LazyColumn renders only visible items
```

## UI Schema Design

### Core Principles
- **Extensibility**: Open/closed — new component types without breaking old clients
- **Versioning**: Schema version in envelope; component-level version for fine-grained compat
- **Backward compat**: Unknown `type` fields render a `fallback` component
- **Typed actions**: All interactivity described declaratively

### Schema Envelope
```json
{
  "schema_version": "2.1.0",
  "request_id": "req_abc123",
  "screen_id": "home",
  "ttl_seconds": 300,
  "metadata": {
    "user_id": "user_xyz",
    "ab_experiment": "hero_v2",
    "generated_at": "2024-01-15T10:00:00Z"
  },
  "screen": { ... }
}
```

### Component Type System
```
UIComponent (base)
├── container       — root page layout
├── section         — named section with header
├── text            — typography (title, body, caption, label)
├── image           — remote image with aspect ratio + placeholder
├── banner          — hero image with overlay content
├── button          — CTA with primary/secondary/ghost variants
├── vertical_list   — LazyColumn equivalent
├── horizontal_carousel — LazyRow equivalent
├── grid            — LazyVerticalGrid equivalent
├── card            — composable content card
├── divider         — visual separator
├── spacer          — layout spacing
└── unknown         — fallback for future components (renders nothing / placeholder)
```

### Extensibility Contract
Every component has:
- `type`: string — component identifier
- `id`: string — stable ID for diffing/analytics
- `version`: int — component schema version
- `visibility`: object — show/hide rules (platform, feature flag, user tier)
- `analytics`: object — tracking metadata
- `children`: array — nested components (recursive)
- `style`: object — optional style overrides
- `fallback`: UIComponent — rendered if this component fails
