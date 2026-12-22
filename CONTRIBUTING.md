# Contributing to KotlinFormat

[docs/DESIGN.md](docs/DESIGN.md) is the reference for formatting behavior: the output contract, the pipeline, every
rewrite rule and layout decision, and configuration. Read it before changing the formatter, and update it in the same
change as any rule, layout or option change.

## Build

KotlinFormat builds with the Gradle wrapper on a JDK 21 toolchain, and with a current stable Rust toolchain: the Gradle
and IDE plugins bundle the Rust executable, which their builds compile with Cargo.

- `./gradlew build` compiles, runs all tests and fails when a Kotlin file in this repository is not formatted.
- `./gradlew format` formats this repository with the formatter built from these sources. Run it before finishing any
  change to a Kotlin file.
- `./gradlew :cli:installDist` builds the command to `cli/build/install/kotlinformat/bin/kotlinformat`.
- `./gradlew -p intellij-plugin buildPlugin` builds the IDE plugin. `intellij-plugin` is a Gradle build of its own
  that includes this one, so `./gradlew build` never downloads an IDE.

## Rust command

The following commands run from the repository root.

```sh
cargo build --locked --release --manifest-path rust/Cargo.toml
cargo test --locked --manifest-path rust/Cargo.toml
```

For a profile-guided build on Unix, install `rustup component add llvm-tools` and run
`rust/verification/profile.sh`. It trains on this repository and its fixtures and produces
`rust/target/pgo/release/kotlinformat`. Keep benchmark inputs separate from that training set.

`cargo test` covers the rules, layout, options, cache and command line, and runs every fixture. CI also requires
`cargo fmt --check` and `cargo clippy --locked --all-targets -- -D warnings` to pass in `rust/`.

To check the formatter on real code, run the following with one or more directories. It formats every Kotlin file with
the default options and at `maxLineLength = 60`, and fails when formatting fails or a second run changes the output.

```sh
cargo run --release --locked --manifest-path rust/Cargo.toml --example corpus -- path/to/code
```

The plugins' builds bundle the executable for the computer they run on. To bundle all supported platforms, pass
`-Pkotlinformat.binaries=<dir>` with a directory that holds `linux-arm64/kotlinformat`, `linux-x64/kotlinformat`,
`macos-arm64/kotlinformat`, `macos-x64/kotlinformat` and `windows-x64/kotlinformat.exe`. The build fails when one is
missing. Every CI run keeps these files as its artifacts.

To compare the Rust parser's syntax trees with the pinned JetBrains parser's, run the following in a shell with
pipeline failure propagation. Set `src` to the absolute path of another directory of Kotlin sources to compare a
larger corpus.

```sh
set -o pipefail
src=$PWD/core/src/test/resources/fixtures
./gradlew -q :core:compilerTrees -Pcorpus="$src" |
  cargo run --quiet --locked --manifest-path rust/Cargo.toml --example compare_trees -- "$src"
```

To compare output against an existing reference directory with the same relative paths, run
`cargo run --release --locked --manifest-path rust/Cargo.toml --example cmp -- INPUT EXPECTED 120`.
Both directories should contain only the Kotlin files under test. The comparison uses the default options at
the given width. Pass the expected directory twice to check idempotence.

## Modules

| Module | Artifact | Contents |
|---|---|---|
| `core` | `kotlinformat-core` | `KotlinFormatter` API, parser, rewrite rules, layout engine, equivalence check |
| `cli` | `kotlinformat-cli` | Command-line entry point |
| `rust` | | The Rust command. Its Gradle project provides the executables that the plugins bundle |
| `gradle-plugin` | `kotlinformat-plugin` | Gradle plugin with the `kotlinformat` and `kotlinformatCheck` tasks. Bundles the Rust executables |

The artifacts are published in the group `com.siimkinks.kotlinformat`.

`intellij-plugin` holds the plugin for IntelliJ IDEA and Android Studio. It is not published: its zip bundles
the Rust executables and runs the one for the computer in a separate process.

## Changing the formatter

- Every layout or rule change needs fixtures in `core/src/test/resources/fixtures`: `<name>.input.kt` and
  `<name>.expected.kt`, plus `<name>.kotlinformat` for options other than the defaults. Review generated expected
  files by hand.
- A layout or rule change reformats this repository too. Run `./gradlew format` and keep the reformatted sources in
  the same change.
- Run the formatter on real code with `corpusTest` (below). It must report zero failures.
- Rule order is part of the output contract. Append new rules deliberately.

## Continuous integration

`.github/workflows/ci.yml` runs on every push to `main` and every pull request:

- the Rust tests on every platform the plugins bundle an executable for, followed by a build of that executable, and the
  Rust format and lint checks
- the `corpus` check and the syntax tree comparison on a pinned commit of kotlinx.coroutines
- `./gradlew build`, and the IDE plugin's tests and build, with the executables of all platforms bundled
- the Gradle plugin's tests on macOS and Windows as well

It pins the Rust version in `RUSTUP_TOOLCHAIN`. `verifyPlugin` and `nativeImageTest` don't run in CI.

## Testing

- `./gradlew build` runs unit tests and fixtures. Each fixture must format to its expected file, stay unchanged when
  formatted again, and format to the same output after its whitespace is randomly perturbed.
- `./gradlew build` also runs `formatCheck`, which fails when a Kotlin file in this repository is not formatted by the
  formatter built from these sources, so a layout change and the sources it reformats land together. Fixtures are
  excluded by the root `.kotlinformat` file.
- `./gradlew corpusTest -Pcorpus=<dir>[:<dir>...]` formats every Kotlin file under the given directories, with the
  default options and at `maxLineLength = 60`, and checks that formatting never fails, never changes program structure
  and is idempotent. It also reports which node types are most often still copied through. A shallow clone of
  [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) is a good corpus.
- `./gradlew :cli:nativeImageTest` builds the native executable and checks that it formats every fixture exactly like
  the command on the JVM. Run it after upgrading the Kotlin compiler dependency.
- `./gradlew -p intellij-plugin test` runs the IDE plugin's tests in a headless IDE, which Gradle downloads once. They
  reformat and save real files through the IDE with the executable built from these sources.
  `./gradlew -p intellij-plugin verifyPlugin` checks the plugin's use of IDE classes against the oldest IDE it
  supports and the latest stable IntelliJ IDEA, which Gradle downloads once per release. Format on save extends a class
  of the IDE's `impl` package, which a new IDE release may change, so run it when a new IDE version comes out and before
  a release. `"-PverifierIde=<path to an installed IDE>"` adds that IDE to the check, and
  `./gradlew -p intellij-plugin runIde` starts an IDE with the plugin installed.

## License

By contributing, you agree that your contributions are licensed under the [Apache License 2.0](LICENSE).
