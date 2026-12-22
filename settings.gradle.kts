import org.gradle.jvm.toolchain.JavaToolchainDownload
import org.gradle.jvm.toolchain.JavaToolchainRequest
import org.gradle.jvm.toolchain.JavaToolchainResolver
import org.gradle.jvm.toolchain.JavaToolchainResolverRegistry
import org.gradle.jvm.toolchain.JvmVendorSpec
import org.gradle.platform.Architecture
import org.gradle.platform.OperatingSystem
import java.net.URI
import java.util.Optional
import javax.inject.Inject

rootProject.name = "kotlinformat"

pluginManagement {
  repositories {
    gradlePluginPortal()
    mavenCentral()
  }
}

dependencyResolutionManagement {
  repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
  repositories {
    mavenCentral()
  }
}

include(":core", ":cli", ":rust", ":gradle-plugin")

apply<OracleGraalVmDownloads>()

// Gradle's own toolchain download plugin knows only GraalVM Community Edition, so Oracle GraalVM, which
// `:cli:nativeImage` asks for, comes from Oracle's download site.
abstract class OracleGraalVm : JavaToolchainResolver {
  override fun resolve(
    request: JavaToolchainRequest
  ): Optional<JavaToolchainDownload> {
    val toolchain = request.javaToolchainSpec
    val platform = request.buildPlatform
    val system = when (platform.operatingSystem) {
      OperatingSystem.MAC_OS -> "macos"
      OperatingSystem.LINUX -> "linux"
      OperatingSystem.WINDOWS -> "windows"
      else -> null
    }
    val architecture = when (platform.architecture) {
      Architecture.X86_64 -> "x64"
      Architecture.AARCH64 -> "aarch64"
      else -> null
    }
    val archive = when (system) {
      "windows" -> "zip"
      else -> "tar.gz"
    }
    val version = toolchain.languageVersion.get()
    val isGraalVm = toolchain.vendor.get() == JvmVendorSpec.ORACLE &&
        toolchain.nativeImageCapable.getOrElse(false)
    val file = "graalvm-jdk-${version}_$system-${architecture}_bin.$archive"
    return when {
      !isGraalVm ||
          system == null ||
          architecture == null -> Optional.empty()
      else -> Optional.of(
        JavaToolchainDownload.fromUri(URI("https://download.oracle.com/graalvm/$version/latest/$file"))
      )
    }
  }
}

abstract class OracleGraalVmDownloads @Inject constructor(
  private val resolvers: JavaToolchainResolverRegistry
) : Plugin<Settings> {
  override fun apply(settings: Settings) {
    settings.pluginManager.apply("jvm-toolchain-management")
    resolvers.register(OracleGraalVm::class.java)
    settings
      .toolchainManagement
      .jvm
      .javaRepositories
      .repository("oracleGraalVm") {
        resolverClass = OracleGraalVm::class.java
      }
  }
}
