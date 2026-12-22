plugins {
  alias(libs.plugins.kotlin.jvm)
  `maven-publish`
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

tasks.register<JavaExec>("compilerTrees") {
  description = "Prints the compiler's syntax trees: ./gradlew -q :core:compilerTrees -Pcorpus=<dir>"
  group = "verification"
  mainClass = "com.siimkinks.kotlinformat.syntax.CompilerTreesKt"
  classpath = sourceSets.test.get().runtimeClasspath
  args(
    rootProject.file(
      providers
        .gradleProperty("corpus")
        .getOrElse("core/src/test/resources/fixtures")
    )
  )
}

tasks.register<Test>("corpusTest") {
  description = "Formats an external corpus: ./gradlew corpusTest -Pcorpus=<dir>[:<dir>...]"
  group = "verification"
  testClassesDirs = sourceSets.test.get().output.classesDirs
  classpath = sourceSets.test.get().runtimeClasspath
  useJUnitPlatform {
    includeTags("corpus")
  }
  systemProperty(
    "kotlinformat.corpus",
    providers.gradleProperty("corpus").getOrElse("")
  )
  maxHeapSize = "2g"
  outputs.upToDateWhen { false }
  testLogging {
    showStandardStreams = true
  }
}
