<!--suppress HtmlDeprecatedAttribute -->
<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/logo/logo-dark.svg">
    <img src="docs/logo/logo.svg" alt="kotlinformat" width="360">
  </picture>
</h1>

A heavily opinionated Kotlin formatter that pairs SwiftFormat-style configurable rewrite rules
with ktfmt-style deterministic layout: code that differs only in whitespace always formats to the same output.

## How it works

1. **Parse** with the Kotlin compiler's own PSI parser (`kotlin-compiler-embeddable`), so every construct parses
   exactly as the compiler sees it.
2. **Rewrite** with small, independently configurable rules (`core/.../rewrite`). Each rule turns the syntax tree into
   text edits. Rules run in a fixed order, and whole passes repeat until no rule makes an edit.
3. **Lay out** by turning the tree into a Wadler/Oppen-style document of text, groups, indents and possible line
   breaks (`core/.../layout`), then printing it within the line width. The original whitespace is ignored except blank
   lines (capped at one) and comments.
4. **Check** by re-parsing the output and comparing its tree to the rewritten input with whitespace ignored. A
   mismatch is reported as a formatter bug and nothing is written.

## Usage

KotlinFormat is not published to a public repository. Build it from source and publish it to your own:

```sh
./gradlew publishToMavenLocal                                 # to ~/.m2/repository
./gradlew publish -PpublishUrl=https://maven.example.com/releases \
  -PpublishUsername=<user> -PpublishPassword=<password>       # to your own Maven repository
```

### Gradle

Make the repository you published to available for plugins and dependencies in `settings.gradle.kts`, limited to
this project's group:

```kotlin
pluginManagement {
  repositories {
    mavenLocal {
      content { includeGroup("com.siimkinks.kotlinformat") }
    }
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositories {
    mavenLocal {
      content { includeGroup("com.siimkinks.kotlinformat") }
    }
    mavenCentral()
  }
}
```

Apply the plugin once, in the root `build.gradle.kts`:

```kotlin
plugins {
  id("com.siimkinks.kotlinformat") version "1.0.0-SNAPSHOT"
}
```

| Task | What it does |
|---|---|
| `kotlinformat` | Formats every `.kt` and `.kts` file under the root directory in place. |
| `kotlinformatCheck` | Fails if any of those files is not formatted. It lists the files and the task that fixes them. `check` depends on it, so `./gradlew check` enforces formatting in CI. |

The plugin applies Gradle's `lifecycle-base` plugin, which provides `check`. Both tasks skip hidden and `build`
directories, and the files that a `.kotlinformat` file excludes. `kotlinformatCheck`
runs again only when a Kotlin file, a `.kotlinformat` file or the formatter changes, and then formats only the files
that changed since they were last found formatted. The formatter runs in its own
process, so it shares no classpath with the build. The plugin needs Gradle 9 or newer, running on JDK 21 or newer.

The tasks run the formatter version that the root `.kotlinformat` file requires, or else the version of the plugin.
That version must be in the repository above.

### Command line

```sh
./gradlew :cli:installDist
cli/build/install/kotlinformat/bin/kotlinformat src/          # format in place
cli/build/install/kotlinformat/bin/kotlinformat --check src/  # list unformatted files, exit 1 if any
cli/build/install/kotlinformat/bin/kotlinformat - < Foo.kt    # stdin to stdout
cli/build/install/kotlinformat/bin/kotlinformat --stdin-name src/build.gradle.kts - < buffer
cli/build/install/kotlinformat/bin/kotlinformat --version
```

`--check` prints the files that need formatting and the command that fixes them. `--stdin-name` formats stdin as the
file at that path, for editors and hooks: a `.kts` path is formatted as a script, the `.kotlinformat` for that path
applies, and a file it excludes is printed unchanged. Errors then name that path. Exit codes: `0` success, `1`
`--check` found unformatted files, `2` usage, config or syntax error, or a file the formatter failed on, which is
reported and left unchanged while the other files are still formatted. The command needs JDK 21 or newer.

Files that an earlier run found formatted are skipped: the command remembers their hashes in your cache directory
(`~/Library/Caches/kotlinformat`, `~/.cache/kotlinformat` or `%LOCALAPPDATA%\kotlinformat`). `--cache-dir <dir>` puts
the cache elsewhere, and `--no-cache` turns it off. The cache never changes what a run reports or writes.

#### Native executable

The command also builds as a native executable that needs no JDK to run. It starts in about 20 ms instead of 0.6 s
and checks a codebase about three times as fast, with the same output:

```sh
./gradlew :cli:nativeImage
cli/build/native/kotlinformat --check src/
```

The build uses [Oracle GraalVM](https://www.graalvm.org/downloads/) for JDK 25. Gradle uses an installed one when it
finds it and otherwise downloads it once, about 350 MB, into its own JDK directory. The executable runs only on the
operating system and processor architecture it was built on.

### Configuration

The defaults need no configuration. To change an option, add a `.kotlinformat` file to the repository root:

```
version = 1.0.0-SNAPSHOT
maxLineLength = 100
disabledRules = sortImports
formatScripts = false
exclude = vendor, **/fixtures/*.input.kt
```

- `version` makes a formatter of any other version refuse to run, so everyone formats with the same one.
- `formatScripts = false` leaves `.kts` files alone.
- `exclude` lists files and directories to leave alone, as paths relative to the file. `*` and `?` match within a
  name, and `**` matches across directories.

A file is formatted with the nearest `.kotlinformat` in its directory or its parents, up to the repository root. The
options are listed in [docs/DESIGN.md](docs/DESIGN.md#configuration).

See [docs/DESIGN.md](docs/DESIGN.md) for the output contract, every rewrite rule and layout decision, and
configuration.

## Modules

| Module | Artifact | Contents |
|---|---|---|
| `core` | `kotlinformat-core` | `KotlinFormatter` API, parser, rewrite rules, layout engine, equivalence check |
| `cli` | `kotlinformat-cli` | Command-line entry point |
| `gradle-plugin` | `kotlinformat-plugin` | Gradle plugin with the `kotlinformat` and `kotlinformatCheck` tasks |

The artifacts are published in the group `com.siimkinks.kotlinformat`.

## Testing

- `./gradlew build` runs unit tests and fixtures. Each fixture in `core/src/test/resources/fixtures` must format to
  its expected file, stay unchanged when formatted again, and format to the same output after its whitespace is
  randomly perturbed. A `<name>.kotlinformat` file next to a fixture sets its options.
- `./gradlew build` also runs `formatCheck`, which fails when a Kotlin file in this repository is not formatted by
  the formatter built from these sources, so a layout change and the sources it reformats land together.
  `./gradlew format` formats them. Fixtures are excluded by the root `.kotlinformat` file.
- `./gradlew corpusTest -Pcorpus=<dir>[:<dir>...]` formats every Kotlin file under the given directories, with the
  default options and at `maxLineLength = 60`, and checks that formatting never fails, never changes program
  structure and is idempotent. It also reports which node types are most often still copied through.
- `./gradlew :cli:nativeImageTest` builds the native executable and checks that it formats every fixture exactly
  like the command on the JVM. Run it after upgrading the Kotlin compiler dependency.
