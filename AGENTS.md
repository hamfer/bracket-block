# AGENTS.md

Guidance for any AI coding agent (Claude Code, Codex, Copilot, Cursor, Gemini, etc.) working in this repository.

## Project Overview

**Bracket Block** is an IntelliJ Platform plugin that highlights nested code blocks (brackets, braces, parentheses, quotes) with a configurable gradient/solid background and border. It shows the scope of the block containing the caret, with animated moves/entrances/fade-outs between blocks and to/from empty.

## Build & Test Commands

```bash
# Run all tests (46 test classes)
./gradlew test

# Run a single test class
./gradlew test --tests "com.github.hamfer.bracketblock.GeneralPluginTests"

# Run a single test method
./gradlew test --tests "com.github.hamfer.bracketblock.AnimationSettingsTests.testAnimationOffSnapsToTheNewBlock"

# Force re-run tests (bypass Gradle cache)
./gradlew test --rerun-tasks

# Build the plugin (creates build/distributions/*.zip)
./gradlew buildPlugin

# Build without launching the searchable-options IDE (use when another IDEA instance is running)
./gradlew buildPlugin -x buildSearchableOptions

# Run the IDE with the plugin for manual testing
./gradlew runIde

# Clean build
./gradlew clean
```

`buildSearchableOptions` may fail with `Only one instance of IDEA can be run at a time` when another JetBrains IDE is open; use `-x buildSearchableOptions` or close the other IDE.

## Architecture

### Core Components

| Component | Purpose |
|-----------|---------|
| `BracketBlockHighlighter` | Finds the closest brace pair at the caret and creates/clears range highlighters via the language listener |
| `BraceListener` / `BraceListenerMeta` | Interface every language listener fulfils (settings, supported languages, `findClosestBracePair`, `highlight`) and the metadata contract for registration |
| `BraceListenerFactory` | Ordered registry of language listener metas; selects a listener by extension/language id and falls back to `DefaultBraceListener` |
| `StrategyBraceListener` | Strategy-driven listener base: owns settings lookup, candidate priority, innermost selection, caret containment, highlight filters and rendering |
| `DefaultBraceListener` | Fallback for languages without their own listener; composes `PlatformBraceStrategy`, `TextDelimiterStrategy` and `TokenStringStrategy` |
| `ListenerContext` / `DocumentPsiContext` | Shared listener context (editor, PSI file, settings state) plus one cached PSI snapshot/leaves/elements per document stamp |
| `BraceMatchingUtilAdapter` | Wrapper around IntelliJ's brace/token scanning for left/right braces and string tokens |
| `HighlightGeometryCalculator` | Pure geometry: computes visual-line paint spans from a `BracePair` and settings (brace/indent exclusion, folded lines, longest visual line, triple-quote and heredoc delimiters) |
| `HighlightShape` | Immutable painted object: per-line `HighlightRect`s, alpha, bounds and one `outline(cornerArc)` contour shared by background and border; owns geometry morph helpers |
| `HighlightRenderer` | `CustomHighlighterRenderer` that asks the animator for a `HighlightShape` and paints fill + stroke from its contour; caches geometry/contours for large blocks |
| `HighlightAnimator` | Per-editor animation state (`WeakHashMap<Editor, ...>`): glide between blocks, entrance from empty, ghost fade-out, smooth hand-over between phases |
| `BracketBlockCaretListener` | Listens to caret, document and settings changes; owns highlighters and the whole-document ghost marker highlighter that paints fade-outs |
| `BracketBlockEditorFactoryListener` | Creates and disposes the caret listener per editor |

### Language Listener Architecture

Listeners live in `src/main/kotlin/com/github/hamfer/bracketblock/listeners/lang/`, one file per language.

- `LanguageSpec` - declarative description of a language: ids, pairs per symbol category, multiline categories, angle-bracket ancestor markers, structured tag targets, string markers, opaque-string markers (e.g. Ruby heredoc bodies), pair ancestor markers (e.g. Rust closure `| |`), and extra strategies. `LanguageSpec.settings` generates the `LanguageSymbolSettings` / `SymbolCategory` list.
- `languageSpec(...)` and `languageMeta(spec, creator)` - builder and `BraceListenerMeta` delegating helper so a language file is just the spec, a small class extending `StrategyBraceListener`, and a companion.
- Strategies live in `listeners/strategies/`:
  - `PsiDelimiterStrategy` - PSI leaf/element pairing (`NAME to NAME`, `PSI_TEXT:x to PSI_TEXT:x`, `PSI:TYPE` structured pairs), with per-category ancestor validation via `AnglePairValidator`
  - `PsiStringStrategy` - PSI literal resolution by element markers, standalone quote leaves and raw quoted fallback; honors opaque ancestors and multiline policy
  - `XmlTagResolver` - XML/HTML tag-body pair resolution
  - `PlatformBraceStrategy` / `TokenStringStrategy` - token-stream fallback used by `DefaultBraceListener`
  - `TextDelimiterStrategy` - text-level scanner fallback for file types whose lexer/brace matcher does not expose all delimiters (e.g. `<`/`>` on custom file types)

Supported language listeners: Java, Kotlin, HTML, XML, JSON, YAML, TOML, Python, PHP, SQL, C, C++, C#, Rust, Ruby, Scala, CSS, Go, Groovy, Markdown, JavaScript/TypeScript, React (JSX/TSX), Vue (SFC).

Vue specifics: Vue PSI names the `<script>`/`<style>` blocks `VUE:STUBBED_TAG` and `<template>` `VUE:TEMPLATE_TAG`; these must be included in `xml_body` pairs and `tagPairTargets` (alongside `XML_TAG`/`HTML_TAG`) or the script body falls back to the outer `<html>` tag.

### Adding a Language

1. Create `listeners/lang/<Language>BraceListener.kt` with a private `languageSpec(...)` and a class extending `StrategyBraceListener` plus `companion object : BraceListenerMeta by languageMeta(SPEC, ::<Language>BraceListener)`.
2. Register the companion in `BraceListenerFactory.listenerMetas` (more specific languages before generic ones).
3. Add a sample under `src/main/resources/sample/` and register it in `SettingsCodePreview`'s `PreviewSample.ALL`.
4. Add `src/test/kotlin/com/github/hamfer/bracketblock/listeners/lang/<Language>BraceListenerTest.kt` extending `LanguageListenerTestBase`.

### Settings

- `PluginSettingsState` - persisted data class (background/border modes, gradient stops, colors, border width/style/gaps, `cornerArc`, animation toggle/speed/curve, filters, per-language symbol toggles)
- `PluginSettings` - persistent service exposing `state`, color helpers and load/save
- `PluginSettingsConfigurable` - settings page; applies or resets settings and triggers `BracketBlockCaretListener.refreshAll()`
- `PluginSettingsComponent` - Swing UI (color pickers, gradient stop editors, animation and border controls, tabbed per-language symbol checkboxes)
- `SettingsCodePreview` - sample-code preview painted with the settings currently being edited (uses the listener's `previewStateProvider`)

### Key Settings

- `enableAnimation`, `animationSpeedScale` (0.1..3, 0.1 steps), `animationCurve` (`LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`)
- `enableBackground`, `backgroundMode` (`SOLID` / `GRADIENT`), `solidBackgroundColor`, `gradientStops`, `gradientAngle`
- `enableBorder`, `borderMode`, `solidBorderColor`, `borderGradientStops`, `borderGradientAngle`, `borderWidth`, `cornerArc`, `borderStyle` (solid/dashed/dotted/dash-dot/long-dash), `borderDashGap`, `borderDotGap`
- `excludeBracesFromHighlight`, `excludeIndentWhenBracesTrimmed`
- `onlyMultilineHighlight`, `removeHighlightWhenEmpty`
- `languageSymbolsEnabled` - per-language, per-category symbol toggles (parentheses, brackets, braces, angles, quotes, pipes, heredoc, xml body)

### Brace Matching & Highlight Flow

1. Caret moves → `BracketBlockCaretListener.caretPositionChanged()`
2. `BracketBlockHighlighter.findClosetBracePair(offset)` delegates to the language listener resolved via `BraceListenerFactory`, which queries its strategies (PSI delimiters/strings or fallback strategies) through `StrategyBraceListener`
3. `highlightBracketBlock()` creates a `RangeHighlighter` with `HighlightRenderer` and primes `HighlightAnimator.prepare(...)`; with no pair it calls `presentEmpty(...)` to start a ghost fade-out
4. On paint, `HighlightRenderer.paint` gets `HighlightAnimator.shapeFor(...)` and paints that `HighlightShape`
5. Ghost fade-out is hosted by a temporary whole-document range highlighter painted with `HighlightAnimator.ghostShape()`

### Rendering Details

- Uses `HighlighterTargetArea.EXACT_RANGE`
- Background fill and border stroke both follow one `Path2D.Float` contour from `HighlightShape.outline(cornerArc)`
- Gradients are anchored to `HighlightShape.bounds` (full shape, not viewport-clipped rects) and the configured angle
- Entrance from empty morphs the line stack out of the editor viewport band by band; ghost fade-out is the reverse
- Moves preserve the closing line as the last rectangle so the bottom-right notch glides instead of jumping
- Hand-over between phases starts from the exact shape and alpha currently painted, never snapping
- Handles multiline, folded lines, brace exclusion, indent exclusion, brace-only line trimming, triple-quoted delimiters and heredoc delimiters (`<<~TAG` ... `TAG`)

## Test Structure

`src/test/kotlin/com/github/hamfer/bracketblock/` contains 46 test classes plus `TestCalculator` helper.

- `GeneralPluginTests`, `MultilineHighlightTests`, `NestedBracketResolutionTests`, `SiblingBraceMatchingTests`, `BlockCaretRegressionTests`, `ApostropheQuoteRegressionTests` - highlight geometry/matching via pixel sampling (`BasePlatformTestCase`, `PlainTextFileType.INSTANCE`)
- `ExcludeBracesFromHighlightTests`, `ExcludeIndentWhenBracesTrimmedTests`, `HighlightFilterSettingsTests`, `LanguageListenerSettingsTests` - settings-driven behavior
- `HighlightGeometryCalculatorTests`, `HighlightGeometryCalculatorUnitTests`, `BraceMatchingUtilAdapterTests`, `StringSymbolMatchingTests` - unit-level geometry/matching
- `BorderSettingsTests`, `AnimationSettingsTests`, `SettingsCodePreviewTests`, `HighlightRenderLoadTest` - rendering, animation phases/timing/smooth hand-over, preview, load
- `PsiLanguageListenerTests` - PSI listener integration (XML body, Java literals, comments, preview samples)
- `listeners/lang/<Language>BraceListenerTest` - one sample-driven test per language using `LanguageListenerTestBase`; `JavaLargeFileLoadTest` covers the 10k-line load sample
- `AnimationSettingsTests` injects a manual clock (`animator.clock = { now }`) and steps `animator.settle()` to avoid sleeping

## Development Notes

- IntelliJ Platform Gradle Plugin 2.5.0 with version catalog (`gradle/libs.versions.toml`)
- Platform type `IU`, version `2025.1.1`, since build `223` (see `gradle.properties`)
- Test IDE plugins are configured in `gradle.properties` (`platformPlugins` / `platformBundledPlugins`); do not add a plugin that breaks the headless test sandbox
- Kotlin 2.1.20, JVM 17, Gradle 8.13
- Configuration cache and build cache enabled in `gradle.properties`
- Tests run headless in the IntelliJ test sandbox
- `.kotlin/` holds local Kotlin compiler session artifacts and is ignored
- Keep sample resources LF-only where tests assert line separators
