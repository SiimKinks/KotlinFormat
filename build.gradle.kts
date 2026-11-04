import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
  alias(libs.plugins.kotlin.jvm) apply false
}

subprojects {
  group = "com.siimkinks.kotlinformat"
  version = "0.1.0-SNAPSHOT"

  pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
    extensions.configure<KotlinJvmProjectExtension> {
      jvmToolchain(rootProject.libs.versions.java.version.get().toInt())
      explicitApi()
    }
  }

  tasks.withType<Test>().configureEach {
    useJUnitPlatform()
  }
}
