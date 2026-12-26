# bracket-block

![Build](https://github.com/Hamfer/bracket-block/workflows/Build/badge.svg)
[![Version](https://img.shields.io/jetbrains/plugin/v/23199-bracket-block.svg)](https://plugins.jetbrains.com/plugin/23199-bracket-block)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/23199-bracket-block.svg)](https://plugins.jetbrains.com/plugin/23199-bracket-block)

<!-- Plugin description -->
<p><b>Bracket Block</b> highlights the nested code block (brackets, braces, parentheses, or quotes) that contains the caret, making scope boundaries visible at a glance.</p>
<ul>
  <li>Highlights the innermost matching bracket pair and its full visual-line scope, including multiline and folded blocks</li>
  <li>Language-aware matching for Java, Kotlin, JavaScript/TypeScript, React, Vue, HTML, XML, JSON, YAML, TOML, Python, PHP, SQL, C, C++, C#, Rust, Ruby, Scala, CSS, Go, Groovy and Markdown</li>
  <li>Customizable background (solid or multi-stop gradient) and border (solid or gradient, with solid, dashed, dotted, dash-dot, or long-dash styles)</li>
  <li>Smooth animations when the highlight moves between blocks or appears/disappears: configurable speed (0.1x–3x) and easing curve (linear, ease in, ease out, ease in-out)</li>
  <li>Per-language symbol toggles so you can enable only the brackets, braces, or quotes you care about</li>
  <li>Filters to highlight only multiline pairs and to skip empty blocks</li>
  <li>Options to exclude brace characters from the highlight and align multiline highlights to the shortest body-line indent</li>
  <li>Live code preview inside the settings page</li>
</ul>
<!-- Plugin description end -->

## Features

### Highlight rendering

- The highlight follows the caret and snaps to the innermost enclosing bracket pair.
- Background and border are painted from one shared contour, so they stay aligned during moves and reshape together between single-line and multiline blocks.
- Background supports solid colour or gradient with editable stops and angle.
- Border supports solid colour or gradient, adjustable width, corner radius, and five stroke styles.
- Handles multiline blocks, folded lines, brace-only lines, nested blocks, and longest-line extension.

### Animation

- Moving the caret between two blocks glides the highlight between their shapes.
- Moving to/from no block animates an entrance from the editor viewport or a ghost fade-out toward it.
- Changing target mid-transition continues from the exact shape and opacity on screen instead of snapping.
- Animation can be disabled, and speed/easing can be tuned in settings.

### Languages and symbols

Per-language listeners resolve symbols through each language's PSI when its plugin is installed, and fall back to the default lexer-based listener otherwise:

| Language | Symbols |
|----------|---------|
| Java | `( )`, `[ ]`, `{ }`, `< >`, `' '`, `" "`, `""" """` (text blocks) |
| Kotlin | `( )`, `[ ]`, `{ }`, `< >`, `' '`, `" "`, `""" """`, `` ` ` `` |
| JavaScript / TypeScript | `( )`, `[ ]`, `{ }`, `< >` (generics/JSX), `' '`, `" "`, `` ` ` `` template literals |
| React (JSX/TSX) | JS/TS symbols plus JSX tag bodies |
| Vue (SFC) | template/script/style tag bodies, embedded TS/JS symbols, attribute quotes |
| HTML / XML | `< >` tags, tag bodies (`xml_body`), attribute quotes, embedded JS symbols |
| JSON / YAML / TOML | brackets, braces, quoted / multiline strings |
| Python | `( )`, `[ ]`, `{ }`, `' '`, `" "`, `""" """` |
| PHP | `( )`, `[ ]`, `{ }`, quotes, backticks |
| SQL | `( )`, `[ ]`, `{ }`, `' '`, `" "` |
| C / C++ / C# | `( )`, `[ ]`, `{ }`, `< >` generics, quotes, raw/multiline strings |
| Rust | `( )`, `[ ]`, `{ }`, `< >` generics, closure pipes `| |`, quotes, raw strings |
| Ruby | `( )`, `[ ]`, `{ }`, `' '`, `" "`, backticks, heredocs (`<<~TEXT` … `TEXT`) |
| Scala / Groovy | brackets, braces, quotes, multiline strings, generics |
| CSS | `( )`, `[ ]`, `{ }`, `' '`, `" "` |
| Go | `( )`, `[ ]`, `{ }`, `' '`, `" "`, backtick raw strings |
| Markdown | `( )`, `[ ]`, quotes, inline code / fences |
| Default (all other languages) | `( )`, `[ ]`, `{ }`, `< >`, `' '`, `" "` on one line, plus a text-level delimiter fallback for custom file types |

Each installed language can toggle symbol categories independently in settings.

### Highlight filters

- **Only multiline** — ignore single-line pairs so only blocks spanning multiple lines are highlighted.
- **Remove highlight when empty** — skip pairs whose body is empty.

## Installation

- Using the IDE built-in plugin system:

  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>Marketplace</kbd> > <kbd>Search for "bracket-block"</kbd> >
  <kbd>Install</kbd>

- Manually:

  Download the [latest release](https://github.com/Hamfer/bracket-block/releases/latest) and install it manually using
  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>⚙️</kbd> > <kbd>Install plugin from disk...</kbd>

## Configuration

Open <kbd>Settings/Preferences</kbd>, search for **Bracket Block**, and configure:

- **Background** — enable background, choose solid/gradient mode, colours, stops, and angle
- **Border** — enable border, choose solid/gradient mode, colours/stops, angle, width, corner arc, style, and dash/dot gaps
- **Animation** — enable animation, speed multiplier, and easing curve
- **Highlight** — exclude braces, exclude indent when braces are trimmed, only multiline, remove highlight when empty
- **Languages** — tabbed per-language symbol category checkboxes
- A live code preview reflects changes before you apply them

## Compatibility

- IntelliJ IDEA Community/Ultimate and other JetBrains IDEs based on the IntelliJ Platform
- Since build `231`, targeting platform `2025.1.1` (`IU`)
- Kotlin 2.1.20, JVM 17

## Development

```bash
# Run all tests
./gradlew test

# Run one test class or method
./gradlew test --tests "com.github.hamfer.bracketblock.GeneralPluginTests"
./gradlew test --tests "com.github.hamfer.bracketblock.AnimationSettingsTests.testAnimationOffSnapsToTheNewBlock"

# Build the plugin distribution
./gradlew buildPlugin

# Build without launching the searchable-options IDE (when another IDEA instance is open)
./gradlew buildPlugin -x buildSearchableOptions

# Run a sandbox IDE with the plugin installed
./gradlew runIde
```

See [`AGENTS.md`](AGENTS.md) for architecture details, language-listener guidelines and rendering/animation internals.

## License

This project is licensed under the [MIT License](LICENSE).

---

Plugin based on the [IntelliJ Platform Plugin Template][template].

[template]: https://github.com/JetBrains/intellij-platform-plugin-template
[docs:plugin-description]: https://plugins.jetbrains.com/docs/intellij/plugin-user-experience.html#plugin-description-and-presentation
