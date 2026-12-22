// The Cargo package owns the version, so that the formatter and the plugins that bundle it always share it.
val manifest = checkNotNull(buildscript.sourceFile)
  .resolveSibling("../rust/Cargo.toml")

version = providers
  .fileContents(layout.projectDirectory.file(manifest.path))
  .asText
  .map {
    checkNotNull(Regex("""(?m)^version = "(.+)"$""").find(it)) { "$manifest has no version" }.groupValues[1]
  }
  .get()
