import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.models.ProductRelease
import org.jetbrains.intellij.platform.gradle.tasks.PrepareSandboxTask
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
  alias(libs.plugins.kotlin.jvm.intellij.plugin)
  alias(libs.plugins.intellij.platform)
}

group = "com.siimkinks.kotlinformat"

version = libs.versions.kotlinformat.get()

repositories {
  mavenCentral()
  intellijPlatform {
    defaultRepositories()
  }
}

kotlin {
  jvmToolchain(libs.versions.java.version.get().toInt())
  explicitApi()
  compilerOptions {
    // The plugin runs on the Kotlin standard library of the IDE, which is 2.1 in the oldest supported IDE. The compiler
    // deprecates that version, and the flag silences only that warning.
    apiVersion = KotlinVersion.KOTLIN_2_1
    languageVersion = KotlinVersion.KOTLIN_2_1
    freeCompilerArgs.add("-Xsuppress-version-warnings")
  }
}

val formatter = configurations.create("formatter") {
  isCanBeConsumed = false
  attributes {
    attribute(
      Usage.USAGE_ATTRIBUTE,
      objects.named(Usage.JAVA_RUNTIME)
    )
    attribute(
      Category.CATEGORY_ATTRIBUTE,
      objects.named(Category.LIBRARY)
    )
    attribute(
      LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE,
      objects.named(LibraryElements.JAR)
    )
  }
}

dependencies {
  formatter(libs.kotlinformat.cli)

  intellijPlatform {
    intellijIdeaCommunity(libs.versions.intellij.idea)
    testFramework(TestFrameworkType.Platform)
  }

  testImplementation(platform(libs.junit.bom))
  testImplementation(libs.junit.jupiter)
  testImplementation(libs.junit4)
  testImplementation(libs.truth)
  testRuntimeOnly(libs.junit.vintage.engine)
  testRuntimeOnly(libs.junit.platform.launcher)
}

intellijPlatform {
  projectName = "kotlinformat"
  instrumentCode = false
  pluginConfiguration {
    ideaVersion {
      sinceBuild = "251"
      untilBuild = provider { null }
    }
  }
  pluginVerification {
    ides {
      current()
      latest {
        types = listOf(IntelliJPlatformType.IntellijIdea)
        channels = listOf(ProductRelease.Channel.RELEASE)
      }
      providers.gradleProperty("verifierIde").orNull?.let(::local)
    }
  }
}

tasks.withType<PrepareSandboxTask>().configureEach {
  from(formatter) {
    into(pluginName.map { "$it/formatter" })
  }
}

tasks.test {
  useJUnitPlatform()
}
