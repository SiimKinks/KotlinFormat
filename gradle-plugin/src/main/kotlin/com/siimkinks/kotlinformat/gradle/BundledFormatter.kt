package com.siimkinks.kotlinformat.gradle

import org.gradle.api.GradleException
import java.io.File

internal fun unpackBundledFormatter(
  directory: File,
  system: String = System.getProperty("os.name"),
  architecture: String = System.getProperty("os.arch")
): File {
  val platform = platform(
    system = system,
    architecture = architecture
  )
  val name = when {
    platform.startsWith("windows") -> "kotlinformat.exe"
    else -> "kotlinformat"
  }
  val content = KotlinformatPlugin::class
    .java
    .getResourceAsStream("bin/$platform/$name")
    ?.use { it.readBytes() }
    ?: throw GradleException(
      "The kotlinformat plugin has no formatter for $system on $architecture. Build the kotlinformat command there " +
          "and set the Gradle property kotlinformat.executable to its path."
    )
  val executable = File(directory, name)
  if (
    !executable.isFile ||
    !executable
      .readBytes()
      .contentEquals(content)
  ) {
    executable.writeBytes(content)
  }
  if (!executable.canExecute() && !executable.setExecutable(true)) {
    throw GradleException("Cannot make $executable executable")
  }
  return executable
}

internal fun platform(
  system: String,
  architecture: String
): String {
  val name = when {
    system.startsWith("Mac") -> "macos"
    system.startsWith("Linux") -> "linux"
    system.startsWith("Windows") -> "windows"
    else -> system
  }
  val processor = when (architecture) {
    "amd64",
    "x86_64" -> "x64"
    "aarch64" -> "arm64"
    else -> architecture
  }
  return "$name-$processor"
}
