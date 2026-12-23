<!--suppress HtmlDeprecatedAttribute -->
<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/logo/logo-dark.svg">
    <img src="docs/logo/logo.svg" alt="KotlinFormat" width="360">
  </picture>
</h1>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache%202.0-blue.svg" alt="License: Apache 2.0"></a>
  <a href="https://github.com/SiimKinks/KotlinFormat/actions/workflows/ci.yml"><img src="https://github.com/SiimKinks/KotlinFormat/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI"></a>
</p>

KotlinFormat is a heavily opinionated Kotlin formatter. It pairs SwiftFormat-style configurable rewrite rules with
ktfmt-style deterministic layout: code that differs only in whitespace always formats to the same output.

> [!NOTE]
> Output can still change between versions, so pin the version you format with (see [Configuration](#configuration)).

## Example

Before:

```kotlin
import kotlin.math.max
import java.io.File

data internal class Order constructor(val id: String, val items: List<Item>, val customer: Customer?) {
  override fun toString(): String { return "Order(${id})" }
}

fun Order.total(): Long {
  return items.filter { it.quantity > 0 }.map { item -> item.price * item.quantity }.sum()
}

fun describe(order: Order): String {
  if (order.customer != null && !(order.items.size == 0) && order.customer.isActive && order.total() > 10_000L) {
    return "large order for ${order.customer.name}"
  }
  return "order ${order.id}"
}
```

After:

```kotlin
internal data class Order(
  val id: String,
  val items: List<Item>,
  val customer: Customer?
) {
  override fun toString(): String = "Order($id)"
}

fun Order.total(): Long = items
  .filter { it.quantity > 0 }
  .map { item -> item.price * item.quantity }
  .sum()

fun describe(order: Order): String {
  if (
    order.customer != null &&
    order.items.size != 0 &&
    order.customer.isActive &&
    order.total() > 10_000L
  ) {
    return "large order for ${order.customer.name}"
  }
  return "order ${order.id}"
}
```

Rewrite rules removed the unused imports, the `constructor` keyword, the template braces and the negated comparison,
put the modifiers in order and turned single-return functions into expression bodies. Layout put each parameter, call
in the chain and condition on its own line.

## Why KotlinFormat

- **It rewrites code, not just whitespace.** More than 25 rules remove redundant syntax and normalize what is left.
  Each one can be turned off.
- **Layout ignores the input's whitespace.** The original line breaks never decide the output. Only blank lines
  (capped at one) and comment placement survive.
- **It checks its own output.** Every run re-parses the output and checks that layout changed nothing but whitespace,
  and that no rewrite rule broke the code or touched a comment. A failed check is reported as a formatter bug and the
  file is left unchanged.
- **It is fast.** It is a native executable that starts in a few milliseconds and remembers the files it has already
  found formatted.
- **It replaces your formatter.** It is not compatible with ktlint or ktfmt output, and it has no comment that turns
  formatting off for part of a file.

## Requirements

- The command needs nothing installed. It runs on macOS and Linux, on x64 and ARM64. Windows is not tested or released,
  but you can [build the command from source](CONTRIBUTING.md) there.
- Gradle plugin: Gradle 9 or newer, running on JDK 21 or newer.
- IDE plugin: IntelliJ IDEA or Android Studio 2025.1 or newer. It needs no JDK and no installed command.

## Quick start

Install the command with [Homebrew](https://brew.sh), on macOS or Linux:

```sh
brew tap siimkinks/kotlinformat https://github.com/SiimKinks/KotlinFormat
brew install siimkinks/kotlinformat/kotlinformat

kotlinformat --check path/to/project/
```

Or download it. Each [release](https://github.com/SiimKinks/KotlinFormat/releases) has an archive with the command for
every platform: `macos-arm64` (Apple silicon), `macos-x64`, `linux-arm64` and `linux-x64`.

```sh
version=<latest version>
platform=macos-arm64
curl -fL "https://github.com/SiimKinks/KotlinFormat/releases/download/v$version/kotlinformat-$version-$platform.tar.gz" |
  tar xz kotlinformat

./kotlinformat --check path/to/project/
```

Move `kotlinformat` to a directory on your `PATH` to run it from anywhere. On a Mac, download it with `curl` as above:
macOS blocks the command when a browser downloaded it, because it isn't signed with an Apple developer account.

To build it from source instead, use a current stable Rust toolchain:

```sh
git clone https://github.com/SiimKinks/KotlinFormat.git
cd KotlinFormat
cargo build --manifest-path rust/Cargo.toml --release --locked    # rust/target/release/kotlinformat
```

## Usage

### Command line

```sh
kotlinformat src/                                     # format in place
kotlinformat --check src/                             # list unformatted files
kotlinformat - < Foo.kt                               # stdin to stdout
kotlinformat --stdin-name src/build.gradle.kts - < buffer
kotlinformat --version
```

`--check` prints the files that need formatting and the command that fixes them. `--stdin-name` formats stdin as the
file at that path, for editors and hooks: a `.kts` path is formatted as a script, the `.kotlinformat` for that path
applies, and a file it excludes is printed unchanged. Errors then name that path.

| Exit code | Meaning |
|---|---|
| `0` | Success, also when files that don't parse were skipped with a warning |
| `1` | `--check` found files that need formatting |
| `2` | Usage or config error, stdin that doesn't parse, or a file the formatter failed on. That file is reported and left unchanged, and the other files are still formatted. |

Files that an earlier run found formatted are skipped: the command remembers their hashes in your cache directory
(`~/Library/Caches/kotlinformat`, `~/.cache/kotlinformat` or `%LOCALAPPDATA%\kotlinformat`). `--cache-dir <dir>` puts
the cache elsewhere, and `--no-cache` turns it off. The cache never changes what a run reports or writes.

### Gradle plugin

The plugin is not in a public repository. Publish it to your own, for example Artifactory. Check out the tag of a
release, download that release's `kotlinformat-<version>-all-platforms.zip` and unzip it, and pass the directory with
its contents:

```sh
./gradlew publish -Pkotlinformat.binaries=<directory> \
  -PpublishUrl=https://maven.example.com/releases -PpublishUsername=<user> -PpublishPassword=<password>
```

The plugin bundles the command, and those are the executables for every supported platform. Without
`-Pkotlinformat.binaries` the build compiles the command with Cargo, and the plugin runs only on the platform that built
it. That is enough for `./gradlew publishToMavenLocal` on your own computer.

Make that repository available for plugins in `settings.gradle.kts`, limited to this project's group:

```kotlin
pluginManagement {
  repositories {
    mavenLocal {
      content { includeGroup("com.siimkinks.kotlinformat") }
    }
    gradlePluginPortal()
  }
}
```

Apply the plugin once, in the root `build.gradle.kts`:

```kotlin
plugins {
  id("com.siimkinks.kotlinformat") version "<latest version>"
}
```

| Task | What it does |
|---|---|
| `kotlinformat` | Formats every `.kt` and `.kts` file under the root directory in place. |
| `kotlinformatCheck` | Fails if any of those files is not formatted, and lists them. `check` depends on it, so `./gradlew check` enforces formatting in CI. |

Both tasks skip hidden and `build` directories, and the files that a `.kotlinformat` file excludes. They run the
formatter that the plugin bundles, in a separate process, so the plugin's version decides which formatter runs. When
`.kotlinformat` requires another `version`, the tasks fail: change both together. `kotlinformatCheck` is incremental: it
runs again only when a Kotlin file, a `.kotlinformat` file or the formatter changes, and then checks only the files that
changed.

The Gradle property `kotlinformat.executable` makes both tasks run another `kotlinformat` command, for example
`./gradlew kotlinformatCheck -Pkotlinformat.executable=/absolute/path/to/kotlinformat`.

On a platform without a bundled executable, such as Windows, build the command from source and set
`kotlinformat.executable` to its absolute path in that computer's `~/.gradle/gradle.properties`.

### New Kotlin versions

A project can move to a new Kotlin version before KotlinFormat does. Files without new syntax format as before. A file
whose syntax the formatter can't read yet is left unchanged with a warning, and neither the command nor the Gradle tasks
fail because of it. The warning names the Kotlin version the formatter reads. A plain syntax error gets the same
warning, since the formatter can't tell the two apart, and the compiler reports it anyway.

### IntelliJ IDEA and Android Studio

The plugin makes the IDE's Reformat Code format Kotlin files with KotlinFormat. Download
`kotlinformat-intellij-<version>.zip` from the [releases](https://github.com/SiimKinks/KotlinFormat/releases) and
install it with Settings | Plugins | ⚙ | Install Plugin from Disk. `./gradlew -p intellij-plugin buildPlugin` builds it
from source for the platform it runs on, in `intellij-plugin/build/distributions`.

Out of the box it formats every `.kt` and `.kts` file that a `.kotlinformat` file applies to, with that file's
options, and leaves other projects to the IDE's own formatter. Settings | Tools | kotlinformat changes that:

| Setting | What it does |
|---|---|
| Format Kotlin files with kotlinformat | When a `.kotlinformat` file applies to them (the default), always, or never. Saved in `.idea/kotlinformat.xml`, which a team can commit. |
| Format on save | Formats those files when the IDE saves them, and saves the result. Off by default. It is also listed as "Format with kotlinformat" under Settings \| Tools \| Actions on Save. A file that doesn't parse is saved as it is. |
| Executable | A `kotlinformat` command to run instead of the bundled formatter. This setting is per computer. |

The plugin bundles the formatter of its own version and runs it in a separate process. A project whose `.kotlinformat`
requires another `version` reports that when a file is formatted: point Executable at a command of that version.

- Use Format on save instead of the IDE's own "Reformat code" action on save for Kotlin files. The IDE applies the
  result of its action after the save, which leaves the file modified.
- The plugin formats whole files. Reformatting a selection or only changed lines, Optimize Imports and the formatting
  the IDE does after a refactoring still use the IDE's code style, until the file is next formatted as a whole.
  Setting the IDE's Kotlin indentation to the project's (2 by default, 4 for continuation) keeps the two close.

### Git pre-commit hook

To check staged Kotlin files before every commit, save this as `.git/hooks/pre-commit` and make it executable:

```sh
#!/bin/sh
files=$(git diff --cached --name-only --diff-filter=ACMR -- '*.kt' '*.kts')
[ -z "$files" ] || exec kotlinformat --check $files
```

The hook checks each file as it is in the working tree, not as it is staged, and it doesn't handle file names that
contain spaces.

## Configuration

The defaults (2-space indent, 120 columns) need no configuration. To change an option, add a `.kotlinformat` file to
the repository root:

```properties
version = <latest version>
maxLineLength = 100
disabledRules = sortImports
formatScripts = false
exclude = vendor, **/generated
```

- `version` makes a formatter of any other version refuse to run, so everyone formats with the same one.
- `formatScripts = false` leaves `.kts` files alone.
- `exclude` lists files and directories to leave alone, as paths relative to the file. `*` and `?` match within a
  name, and `**` matches across directories.

A file is formatted with the nearest `.kotlinformat` in its directory or its parents, up to the repository root.
[docs/DESIGN.md](docs/DESIGN.md#configuration) lists every option.

## How it works

1. **Parse** with a lexer and grammar of its own, whose syntax trees are compared with the Kotlin compiler's in CI.
2. **Rewrite** with small, independently configurable rules that turn the syntax tree into text edits. Rules run in a
   fixed order, and whole passes repeat until no rule makes an edit.
3. **Lay out** by turning the tree into a Wadler/Oppen-style document of text, groups, indents and possible line
   breaks, then printing it within the line width.
4. **Check** by re-parsing the output and comparing its tree to the rewritten input with whitespace ignored.

[docs/DESIGN.md](docs/DESIGN.md) is the reference for the output contract, every rewrite rule and every layout
decision.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for the build, the modules and how changes are tested.

## License

KotlinFormat is licensed under the [Apache License 2.0](LICENSE).
