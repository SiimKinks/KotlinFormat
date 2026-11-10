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

```sh
./gradlew :cli:installDist
cli/build/install/kotlinformat/bin/kotlinformat src/          # format in place
cli/build/install/kotlinformat/bin/kotlinformat --check src/  # list unformatted files, exit 1 if any
cli/build/install/kotlinformat/bin/kotlinformat - < Foo.kt    # stdin to stdout
```

Exit codes: `0` success, `1` `--check` found unformatted files, `2` usage or syntax error.

See [docs/DESIGN.md](docs/DESIGN.md) for the output contract, every rewrite rule and layout decision, and
configuration.

## Modules

| Module | Contents |
|---|---|
| `core` | `KotlinFormatter` API, parser, rewrite rules, layout engine, equivalence check |
| `cli` | Command-line entry point |


## Testing

- `./gradlew build` runs unit tests and fixtures. Each fixture in `core/src/test/resources/fixtures` must format to
  its expected file, stay unchanged when formatted again, and format to the same output after its whitespace is
  randomly perturbed.
- `./gradlew corpusTest -Pcorpus=<dir>[:<dir>...]` formats every Kotlin file under the given directories and checks
  that formatting never fails, never changes program structure and is idempotent. It also reports which node types
  are most often still copied through.
