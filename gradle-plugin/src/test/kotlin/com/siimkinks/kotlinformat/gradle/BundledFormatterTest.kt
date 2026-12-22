package com.siimkinks.kotlinformat.gradle

import com.google.common.truth.Truth.assertThat
import org.gradle.api.GradleException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File

class BundledFormatterTest {
  @TempDir
  lateinit var directory: File

  @Test
  fun `each system and processor has the name of its executable's directory`() {
    val platforms = mapOf(
      "Mac OS X" to "x86_64" to "macos-x64",
      "Mac OS X" to "aarch64" to "macos-arm64",
      "Linux" to "amd64" to "linux-x64",
      "Linux" to "aarch64" to "linux-arm64",
      "Windows 11" to "amd64" to "windows-x64",
      "Windows 11" to "aarch64" to "windows-arm64",
      "Linux" to "riscv64" to "linux-riscv64",
      "FreeBSD" to "amd64" to "FreeBSD-x64"
    )

    assertThat(
      platforms.mapValues { (host, _) ->
        platform(
          system = host.first,
          architecture = host.second
        )
      }
    )
    .isEqualTo(platforms)
  }

  @Test
  fun `a platform without an executable is an error that names the property to set`() {
    val error = assertThrows<GradleException> {
      unpackBundledFormatter(
        directory = directory,
        system = "Windows 11",
        architecture = "aarch64"
      )
    }

    assertThat(error.message)
      .isEqualTo(
        "The kotlinformat plugin has no formatter for Windows 11 on aarch64. Build the kotlinformat command there and " +
            "set the Gradle property kotlinformat.executable to its path."
      )
  }

  @Test
  fun `a damaged executable is unpacked again`() {
    val unpacked = unpackBundledFormatter(directory)
    val content = unpacked.readBytes()
    unpacked.writeText("damaged")
    unpacked.setExecutable(false)

    val again = unpackBundledFormatter(directory)

    assertThat(
      listOf(
        again,
        again
          .readBytes()
          .contentEquals(content),
        again.canExecute()
      )
    )
    .isEqualTo(listOf(unpacked, true, true))
  }
}
