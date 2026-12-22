import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
  alias(libs.plugins.kotlin.jvm) apply false
}

subprojects {
  group = "com.siimkinks.kotlinformat"
  version = rootProject.libs.versions.kotlinformat.get()

  pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
    extensions.configure<KotlinJvmProjectExtension> {
      jvmToolchain(rootProject.libs.versions.java.version.get().toInt())
      explicitApi()
    }
  }
}

tasks.named<Wrapper>("wrapper") {
  gradleVersion = "9.9.1"
  distributionUrl = "https://services.gradle.org/distributions/gradle-$gradleVersion-all.zip"
}
