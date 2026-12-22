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
> KotlinFormat has no releases yet. Output can still change between versions, so pin the version you format with
> (see [Configuration](#configuration)).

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
- **It is fast.** The native executable starts in about 20 ms and caches the files it has already found formatted.
- **It replaces your formatter.** It is not compatible with ktlint or ktfmt output, and it has no comment that turns
  formatting off for part of a file.

## Requirements

- Building the command and the plugins requires a current stable Rust toolchain with Cargo. Running them needs no Rust.
- Gradle plugin: Gradle 9 or newer, running on JDK 21 or newer.
- IDE plugin: IntelliJ IDEA or Android Studio 2025.1 or newer. It needs no JDK and no installed command.
- The older JVM command requires JDK 21 or newer, and building it as a GraalVM executable requires Oracle GraalVM for
  JDK 25, which Gradle downloads when it doesn't find one.

## Quick start

```sh
git clone https://github.com/SiimKinks/kotlinformat.git
cd kotlinformat
cargo build --manifest-path rust/Cargo.toml --release --locked
export PATH="$PWD/rust/target/release:$PATH"

kotlinformat --check path/to/project/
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

### Rust executable

The quick start builds a standalone Rust formatter for the host system. It includes an independent Kotlin parser.
Use `--check` to review the files it would change. The Rust and JVM commands share the same configuration and
fixture suite. They can report different syntax diagnostics.

The Gradle and IntelliJ plugins bundle this executable. Built from source, they bundle it for the computer that builds
them. Continuous integration builds them with the executables for every supported platform: macOS and Linux on x64 and
ARM64, and Windows on x64. To use a plugin on another platform, build the command there and set
`kotlinformat.executable` in the Gradle properties or **Executable** in the IDE's settings to its absolute path.

### JVM and GraalVM commands

Build the JVM reference command with `./gradlew :cli:installDist`. It lives at
`cli/build/install/kotlinformat/bin/kotlinformat`. The JVM command also builds as a native executable. It starts in about 20 ms instead of 0.6 s and checks a codebase about
three times as fast, with the same output:

```sh
./gradlew :cli:nativeImage -Ppgo
cli/build/native/kotlinformat --check src/
```

The build uses [Oracle GraalVM](https://www.graalvm.org/downloads/) for JDK 25. Gradle uses an installed one when it
finds it and otherwise downloads it once, about 350 MB, into its own JDK directory. The executable runs only on the
operating system and processor architecture it was built on. `-Ppgo` first builds an executable that records which
code runs and then optimizes with that recording. It doubles the build time and takes a third off the processor time of
every run, so leave it out only for a quick build.

### Gradle plugin

KotlinFormat is not published to a public repository. Publish it from source to Maven local or to your own
repository:

```sh
./gradlew publishToMavenLocal
./gradlew publish -PpublishUrl=https://maven.example.com/releases \
  -PpublishUsername=<user> -PpublishPassword=<password>
```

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

### New Kotlin versions

A project can move to a new Kotlin version before KotlinFormat does. Files without new syntax format as before. A file
whose syntax the formatter can't read yet is left unchanged with a warning, and neither the command nor the Gradle tasks
fail because of it. The warning names the Kotlin version the formatter reads. A plain syntax error gets the same
warning, since the formatter can't tell the two apart, and the compiler reports it anyway.

### IntelliJ IDEA and Android Studio

The plugin makes the IDE's Reformat Code format Kotlin files with KotlinFormat. Build it and install the zip with
Settings | Plugins | ⚙ | Install Plugin from Disk:

```sh
./gradlew -p intellij-plugin buildPlugin    # intellij-plugin/build/distributions/kotlinformat-<version>.zip
```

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

1. **Parse** with the Kotlin compiler's own lexer and grammar, so every construct parses exactly as the compiler sees it.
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
