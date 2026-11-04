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

tasks.test {
  useJUnitPlatform {
    excludeTags("corpus")
  }
}

val corpusTest by tasks.registering(Test::class) {
  description = "Formats an external corpus: ./gradlew corpusTest -Pcorpus=<dir>[:<dir>...]"
  group = "verification"
  testClassesDirs = sourceSets.test.get().output.classesDirs
  classpath = sourceSets.test.get().runtimeClasspath
  useJUnitPlatform {
    includeTags("corpus")
  }
  systemProperty("kotlinformat.corpus", providers.gradleProperty("corpus").getOrElse(""))
  maxHeapSize = "2g"
  outputs.upToDateWhen { false }
  testLogging {
    showStandardStreams = true
  }
}
