# Design System Document: The Cinematic Editorial

## 1. Overview & Creative North Star
**The Creative North Star: "The Digital Curator"**

This design system moves away from the "catalog" feel of traditional apps and toward a high-end, editorial streaming experience. It treats every frame as a piece of cinema. We break the "template" look by utilizing heavy high-contrast typography scales, intentional asymmetry in layouts, and a "depth-first" philosophy. 

The goal is to evoke the feeling of a darkened theater where the content is the only thing that matters. We achieve this through a "void" background (Deep Black) and a singular, aggressive accent (Vibrant Red) that guides the eye with surgical precision. By overlapping bold imagery with oversized typography, we create an immersive, tactile world that feels bespoke rather than generated.

---

## 2. Colors: The Palette of the Void
We don’t use lines to define space; we use light and shadow.

### The Color Tokens (Material Design Mapping)
*   **Background:** `#131313` (The Base)
*   **Primary:** `#ffb4aa` (Interactive Tint)
*   **Primary Container (The Signature Red):** `#e50914` (The Hero Accent)
*   **Surface Tiers:** 
    *   `surface-container-lowest`: `#0e0e0e`
    *   `surface-container-low`: `#1b1b1b`
    *   `surface-container-high`: `#2a2a2a`
    *   `surface-container-highest`: `#353535`

### The "No-Line" Rule
**Explicit Instruction:** Do not use 1px solid borders to section off content. Boundaries must be defined solely through background color shifts. For example, a card sitting on the `surface` background should be `surface-container-high`. This creates a seamless, high-end feel that avoids the "boxy" look of entry-level UI.

### Surface Hierarchy & Nesting
Treat the UI as physical layers. Use `surface-container-lowest` for background-level utility bars and `surface-container-highest` for interactive elements that need to pop. Think of it as "stacked sheets of dark glass."

### The "Glass & Gradient" Rule
To add soul to the "Deep Black" aesthetic, use Glassmorphism for floating navigation or overlays. Apply a `surface-variant` color at 60% opacity with a heavy (20px+) backdrop-blur. 
*   **Signature Textures:** Use a subtle linear gradient from `primary_container` (#E50914) to `on_secondary_container` (#FF9F93) for main CTAs to give them a 3D, high-gloss finish.

---

## 3. Typography: Editorial Authority
We use two distinct typefaces to create a tension between "Information" and "Experience."

*   **Display & Headlines (Be Vietnam Pro):** This is our "Experience" font. It is bold, modern, and high-impact. Use `display-lg` (3.5rem) for hero titles, often overlapping imagery to create an editorial feel.
*   **Title & Body (Inter):** This is our "Information" font. It is neutral and highly legible. 
    *   **Hierarchy Tip:** Use `label-md` in all-caps with increased letter spacing (0.05rem) for category tags to provide a premium, metadata-heavy look.

---

## 4. Elevation & Depth: Tonal Layering
Traditional drop shadows are too "software-like." We use **Ambient Depth**.

*   **The Layering Principle:** Depth is achieved by "stacking." Place a `surface-container-lowest` card on a `surface-container-low` section to create a soft, natural lift.
*   **Ambient Shadows:** If an element must float (like a modal), use a shadow color tinted with the `on_surface` value at 4% opacity with a 40px blur. It should look like a glow, not a shadow.
*   **The "Ghost Border" Fallback:** If a border is required for accessibility, use the `outline_variant` token at 15% opacity. Never use 100% opaque borders.

---

## 5. Components: Styled for Impact

### Buttons
*   **Primary:** Background: `primary_container` (#E50914), Text: `on_primary_container`. Border-radius: `full`. These should feel like physical "pressable" pills.
*   **Secondary:** Background: `surface-container-highest`, Border: `outline_variant` (20% opacity).
*   **States:** On hover, primary buttons should scale 105% with a subtle glow using `surface_tint`.

### Cards & Lists
*   **Rule:** Forbid divider lines. Separate list items using 16px of vertical white space or by alternating background tones (`surface-container-low` vs `surface-container-high`).
*   **Hero Cards:** Use a vertical gradient overlay (Black to Transparent) over the bottom 40% of the image to ensure typography legibility.

### Selection & Input
*   **Input Fields:** Use `surface-container-lowest` with a "Ghost Border." On focus, the border transitions to `primary_container` (#E50914).
*   **Chips:** Use `md` (0.375rem) roundedness. Selected chips should use the signature red; unselected should be `surface-variant`.

### Featured Component: "The Immersive Carousel"
A bespoke component for this system. Imagery should bleed off the edge of the screen, with the active item using a `xl` (0.75rem) corner radius, while inactive items remain `sm` (0.125rem).

---

## 6. Do’s and Don’ts

### Do:
*   **Do** use asymmetrical margins. For example, a hero title might be indented further than the body text below it to create visual tension.
*   **Do** use large amounts of negative space. "Deep Black" is a luxury; let it breathe.
*   **Do** ensure all "Primary" interactive elements use the `#E50914` red to signal intent clearly.

### Don’t:
*   **Don’t** use pure white (#FFFFFF) for long-form body text. Use `on_surface_variant` (#E9BCB6) to reduce eye strain against the black background.
*   **Don’t** use standard 1px borders. If you feel you need one, try a background color shift first.
*   **Don’t** use generic icons. Use thin-stroke, custom-weight icons that match the `Inter` font weight.