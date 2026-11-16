@file:Suppress("UnstableApiUsage")

import org.gradle.api.tasks.testing.Test

plugins {
  kotlin("jvm") version "2.0.0"
  alias(libs.plugins.ksp)
}

group = "com.example"

val coroutinesVersion = property("coroutines_version").toString()
val atLimit = aaaaaaaaaaaaaaaaaaa.bbbbbbbbbbbbbb().cccccccccccc()
val overLimit = aaaaaaaaaaaaaaaaaa
  .bbbbbbbbbbbbbb()
  .cccccccccccc()
val safeCalls = System.getenv("X")?.toBoolean()
val longSafeCalls = System
  .getenv("CACHE_REDIRECTOR_ENABLED_NAME")
  ?.toBoolean() == true
val jarFile: File = project
  .tasks
  .named<Zip>("jar")
  .get()
  .archiveFile
  .get()
  .asFile
val template = "${providers.gradleProperty("engine").getOrElse("framework")}"

android {
  compileSdk = libs.versions.android.compile.sdk.get().toInt()
  buildToolsVersion = libs.versions.android.build.tools.get()
  exclude(
    group = "org.jetbrains.kotlin",
    module = "kotlin-stdlib"
  )
}

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
}

kotlin.targets.withType<KotlinJvmTarget>().configureEach {
  compilerOptions()
}

tasks
  .matching { it.name == "generatePomFileForKotlinMultiplatformPublication" }
  .configureEach {
    dependsOn(tasks.matching { it.name == "publish" })
  }

targets
  .matching {
    it.name != "metadata" &&
        !it.name.contains("wasm") &&
        !it.name.contains("js") &&
        !it.name.contains("native")
  }
  .all {
    benchmark()
  }

tasks
  .withType<Test>()
  // Every test.
  .configureEach {
    useJUnitPlatform()
  }

if (JavaVersion.current().isJava11Compatible()) {
  module("javafx")
}

if (
  JavaVersion
    .toVersion(jdkToolchainVersion)
    .isCompatibleWith(JavaVersion.VERSION_13)
) {
  jvmArgs("-XX:+AllowRedefinitionToAddDeleteMethods")
}

dependsOn(
  tasks
    .matching { it.name == "publish" }
    .named("generatePomFileForKotlinMultiplatformPublication")
)

fun Project.names() = subprojects.map { it.name }.sorted()

class Example {
  val first = items.map { it.name }.first()
}

plugins {
  alias(libs.plugins.kotlin.jvm) apply false
}

val entries = jars.flatMap { jar ->
  ZipFile(jar).use { zip ->
    zip.entries()
      .asSequence()
      .map(ZipEntry::getName)
      .toList()
  }
}
val names = jars.flatMap { jar ->
  ZipFile(jar).use { zip -> zip.entries().toList() }
}
