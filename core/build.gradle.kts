plugins {
  alias(libs.plugins.kotlin.jvm)
}

kotlin {
  compilerOptions {
    optIn.addAll(
      "org.jetbrains.kotlin.CoreEnvironmentDeprecation",
      "org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi",
      "org.jetbrains.kotlin.config.CompilerConfiguration.Internals"
    )
  }
}

dependencies {
  implementation(libs.kotlin.compiler.embeddable)

  testImplementation(platform(libs.junit.bom))
  testImplementation(libs.junit.jupiter)
  testImplementation(libs.junit.jupiter.params)
  testImplementation(libs.truth)
  testRuntimeOnly(libs.junit.platform.launcher)
}
