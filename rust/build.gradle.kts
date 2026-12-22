plugins { base }

val platforms = listOf(
  "linux-arm64",
  "linux-x64",
  "macos-arm64",
  "macos-x64",
  "windows-x64"
)

fun executable(platform: String) = when {
  platform.startsWith("windows") -> "kotlinformat.exe"
  else -> "kotlinformat"
}

// The plugins look their executable up under the same names, see `platform` in each.
val hostPlatform = run {
  val name = providers.systemProperty("os.name").get()
  val architecture = providers.systemProperty("os.arch").get()
  val system = when {
    name.startsWith("Mac") -> "macos"
    name.startsWith("Linux") -> "linux"
    name.startsWith("Windows") -> "windows"
    else -> name
  }
  val processor = when (architecture) {
    "amd64",
    "x86_64" -> "x64"
    "aarch64" -> "arm64"
    else -> architecture
  }
  "$system-$processor"
}

// An IDE's Gradle daemon often has no Cargo on its PATH, so look first where rustup installs it.
val cargo = run {
  val home = providers
    .environmentVariable("CARGO_HOME")
    .orElse(
      providers.systemProperty("user.home").map { "$it/.cargo" }
    )
    .get()
  listOf("$home/bin/cargo", "$home/bin/cargo.exe")
    .firstOrNull {
      file(it).isFile
    }
    ?: "cargo"
}

val cargoBuild = tasks.register<Exec>("cargoBuild") {
  description = "Builds the formatter's executable for this computer."
  commandLine(
    cargo,
    "build",
    "--release",
    "--locked",
    "--target-dir",
    "target"
  )
  outputs.file("target/release/${executable(hostPlatform)}")
  // Cargo knows better than Gradle whether anything changed, also when the toolchain did.
  outputs.upToDateWhen { false }
}

val binaries = tasks.register<Sync>("binaries") {
  description = "Collects the executables that the Gradle and IntelliJ plugins bundle, in a directory per platform."
  val prebuilt = providers
    .gradleProperty("kotlinformat.binaries")
    .orNull
    ?.let(rootProject::file)
  when (prebuilt) {
    null -> from(cargoBuild) {
      into(hostPlatform)
    }
    else -> {
      val executables = platforms.map { "$it/${executable(it)}" }
      val missing = executables.filterNot {
        prebuilt.resolve(it).isFile
      }
      if (missing.isNotEmpty()) {
        throw GradleException("$prebuilt has no ${missing.joinToString()}")
      }
      from(prebuilt) {
        include(executables)
      }
    }
  }
  into(layout.buildDirectory.dir("binaries"))
  filePermissions {
    unix("rwxr-xr-x")
  }
}

val binariesElements = configurations.create("binariesElements") {
  isCanBeResolved = false
  attributes {
    attribute(
      Usage.USAGE_ATTRIBUTE,
      objects.named("kotlinformat-binaries")
    )
  }
}

artifacts {
  add(binariesElements.name, binaries.map { it.destinationDir }) {
    builtBy(binaries)
  }
}
