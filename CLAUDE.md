# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**Bracket Block** is an IntelliJ Platform plugin that highlights nested code blocks (brackets, braces, quotes) with a configurable gradient/solid background and border. It shows the scope of the block containing the current caret position, with animated moves/entrances/fade-outs between blocks and to/from empty.

## Build & Test Commands

```bash
# Run all tests
./gradlew test

# Run a single test class
./gradlew test --tests "com.github.hamfer.bracketblock.GeneralPluginTests"

# Run a single test method
./gradlew test --tests "com.github.hamfer.bracketblock.AnimationSettingsTests.testAnimationOffSnapsToTheNewBlock"

# Force re-run tests (bypass Gradle cache)
./gradlew test --rerun-tasks

# Build the plugin (creates build/distributions/*.zip)
./gradlew buildPlugin

# Run the IDE with the plugin for manual testing
./gradlew runIde

# Clean build
./gradlew clean
```

## Architecture

### Core Components

| Component | Purpose |
|-----------|---------|
| `BracketBlockHighlighter` | Finds the closest brace pair at the caret and creates/clears range highlighters via the language listener |
| `BraceListener` / `BraceListenerFactory` | Per-language brace-pair detection strategy and language-based factory |
| `DefaultBraceListener` | Shared matching, string-literal and filter logic; `JavaBraceListener`, `KotlinBraceListener`, `JavaScriptTypeScriptBraceListener` extend it with language symbol pairs and multiline literal rules |
| `BraceMatchingUtilAdapter` | Wrapper around IntelliJ's brace/token scanning for left/right brace and string tokens |
| `HighlightGeometryCalculator` | Computes visual-line paint spans from a `BracePair` and settings (brace/indent exclusion, folded lines, longest visual line) |
| `HighlightShape` | Immutable painted object: per-line `HighlightRect`s, alpha, bounds and a single `outline(cornerArc)` contour shared by background and border; owns geometry morph helpers (`entranceRects`, `ghostRectsAt`, `interpolateLists`, `viewportRect`, `morphedOutline`) |
| `HighlightRenderer` | `CustomHighlighterRenderer` that asks the animator for a `HighlightShape` and paints fill + stroke from its contour; `fromState(...)` builds a renderer from settings |
| `HighlightAnimator` | Per-editor animation state (`WeakHashMap<Editor, ...>`): glide between blocks, entrance from empty, ghost fade-out, smooth hand-over between phases via `shapeFor`/`ghostShape`, Swing timer repaints |
| `BracketBlockCaretListener` | Listens to caret, document and settings changes; owns highlighters and the whole-document ghost marker highlighter that paints fade-outs |
| `BracketBlockEditorFactoryListener` | Creates and disposes the caret listener per editor |

### Settings

- `PluginSettingsState` - Persisted data class (background/border modes, gradient stops, colors, border width/style/gaps, `cornerArc`, animation toggle/speed/curve, filters, per-language symbol toggles)
- `PluginSettings` - Persistent service exposing `state`, color helpers and load/save
- `PluginSettingsConfigurable` - Settings page; applies or resets settings and triggers `BracketBlockCaretListener.refreshAll()`
- `PluginSettingsComponent` - Swing UI (color pickers, gradient stop editors, animation and border controls, language symbol checkboxes)
- `SettingsCodePreview` - Sample-code preview painted with the settings currently being edited (uses each listener's `previewStateProvider`)

### Key Settings

- `enableAnimation`, `animationSpeedScale` (0.1..3, 0.1 steps), `animationCurve` (`LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`)
- `enableBackground`, `backgroundMode` (`SOLID` / `GRADIENT`), `solidBackgroundColor`, `gradientStops`, `gradientAngle`
- `enableBorder`, `borderMode`, `solidBorderColor`, `borderGradientStops`, `borderGradientAngle`, `borderWidth`, `cornerArc`, `borderStyle` (solid/dashed/dotted/dash-dot/long-dash), `borderDashGap`, `borderDotGap`
- `excludeBracesFromHighlight`, `excludeIndentWhenBracesTrimmed`
- `onlyMultilineHighlight`, `removeHighlightWhenEmpty`
- `languageSymbolsEnabled` - per-language, per-category symbol toggles (parentheses, brackets, braces, angles, quotes)

### Brace Matching & Highlight Flow

1. Caret moves → `BracketBlockCaretListener.caretPositionChanged()`
2. `BracketBlockHighlighter.findClosetBracePair(offset)` delegates to the language-specific `BraceListener` (resolved via `BraceListenerFactory`), which uses `BraceMatchingUtilAdapter` plus string-literal handling and highlight filters
3. `highlightBracketBlock()` creates a `RangeHighlighter` with `HighlightRenderer` and primes `HighlightAnimator.prepare(...)`; with no pair it calls `presentEmpty(...)` to start a ghost fade-out
4. On paint, `HighlightRenderer.paint` gets `HighlightAnimator.shapeFor(...)` and paints that `HighlightShape`
5. Ghost fade-out is hosted by a temporary whole-document range highlighter painted with `HighlightAnimator.ghostShape()`

### Rendering Details

- Uses `HighlighterTargetArea.EXACT_RANGE`
- Background fill and border stroke both follow one `Path2D.Float` contour from `HighlightShape.outline(cornerArc)`, so they stay in sync during moves
- Gradients are placed using `HighlightShape.bounds` and the configured angle
- Entrance from empty morphs the line stack out of the editor viewport band by band; ghost fade-out is the reverse, with alpha fading out
- Moves preserve the closing line as the last rectangle so the bottom-right notch glides instead of jumping
- Hand-over between phases (entrance → move, ghost → move, entrance/glide → ghost) starts from the exact shape and alpha currently painted, never snapping
- Handles multiline, folded lines, brace exclusion, indent exclusion, brace-only line trimming

## Test Structure

`src/test/kotlin/com/github/hamfer/bracketblock/` contains 16 test classes plus `TestCalculator` helper.

- `GeneralPluginTests`, `MultilineHighlightTests`, `NestedBracketResolutionTests`, `SiblingBraceMatchingTests`, `BlockCaretRegressionTests`, `ApostropheQuoteRegressionTests` - highlight geometry/matching behavior via pixel sampling (`BasePlatformTestCase`, `PlainTextFileType.INSTANCE`)
- `ExcludeBracesFromHighlightTests`, `ExcludeIndentWhenBracesTrimmedTests`, `HighlightFilterSettingsTests`, `LanguageListenerSettingsTests` - settings-driven highlight behavior
- `HighlightGeometryCalculatorTests`, `BraceMatchingUtilAdapterTests`, `StringSymbolMatchingTests` - unit-level geometry/matching
- `BorderSettingsTests`, `AnimationSettingsTests`, `SettingsCodePreviewTests` - rendering, animation phases/timing/smooth hand-over, preview
- `AnimationSettingsTests` injects a manual clock (`animator.clock = { now }`) and steps `animator.settle()` to test transitions without sleeping

## Development Notes

- IntelliJ Platform Gradle Plugin 2.5.0 with version catalog (`gradle/libs.versions.toml`)
- Platform version: `2025.1.1` (`IC`), since build `223` (see `gradle.properties`)
- Kotlin 2.1.20, JVM 17, Gradle 8.13
- Configuration cache and build cache enabled in `gradle.properties`
- Tests run headless in the IntelliJ test sandbox
- `.kotlin/` holds local Kotlin compiler session artifacts and is ignored
