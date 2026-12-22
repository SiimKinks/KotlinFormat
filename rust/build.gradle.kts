import java.io.ByteArrayOutputStream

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

// The repository is formatted by the formatter built from these sources, so a layout change and the sources it
// reformats land together.
val formatter = layout.buildDirectory.file("binaries/$hostPlatform/${executable(hostPlatform)}")

fun Exec.runsFormatter(vararg options: String) {
  dependsOn(binaries)
  workingDir = rootProject.projectDir
  commandLine(
    formatter.get().asFile.path,
    "--no-cache",
    *options,
    "."
  )
}

val format = tasks.register<Exec>("format") {
  group = "formatting"
  description = "Formats every Kotlin file in the repository with the formatter built from these sources."
  runsFormatter()
}

val formatCheck = tasks.register<Exec>("formatCheck") {
  group = "verification"
  description = "Fails if a Kotlin file in the repository is not formatted."
  runsFormatter("--check")
  inputs.file(formatter).withPathSensitivity(PathSensitivity.NONE)
  inputs
    .files(
      fileTree(rootProject.projectDir) {
        include("**/*.kt", "**/*.kts", "**/.kotlinformat")
        exclude("**/build/**", "**/.*/**/*")
      }
    )
    .withPathSensitivity(PathSensitivity.RELATIVE)
  outputs.upToDateWhen { true }
  mustRunAfter(format)
  isIgnoreExitValue = true
  doFirst {
    (this as Exec).errorOutput = ByteArrayOutputStream()
  }
  doLast {
    this as Exec
    when (val exitCode = executionResult.get().exitValue) {
      0 -> Unit
      1 -> throw GradleException("The files listed above are not formatted. To fix, run: ./gradlew format")
      else -> throw GradleException(
        errorOutput
          .toString()
          .trim()
          .ifEmpty { "kotlinformat exited with code $exitCode" }
      )
    }
  }
}

tasks.check {
  dependsOn(formatCheck)
}
