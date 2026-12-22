plugins {
  alias(libs.plugins.kotlin.jvm)
  `java-gradle-plugin`
  `maven-publish`
}

kotlin {
  compilerOptions {
    // Fails the build when the plugin uses a Gradle API that is deprecated.
    allWarningsAsErrors = true
  }
}

val formatter = configurations.create("formatter") {
  isCanBeConsumed = false
  attributes {
    attribute(
      Usage.USAGE_ATTRIBUTE,
      objects.named("kotlinformat-binaries")
    )
  }
}

dependencies {
  formatter(project(":rust"))

  testImplementation(platform(libs.junit.bom))
  testImplementation(libs.junit.jupiter)
  testImplementation(libs.truth)
  testRuntimeOnly(libs.junit.platform.launcher)
}

gradlePlugin {
  plugins {
    register("kotlinformat") {
      id = "com.siimkinks.kotlinformat"
      implementationClass = "com.siimkinks.kotlinformat.gradle.KotlinformatPlugin"
    }
  }
}

tasks.processResources {
  from(formatter) {
    into("com/siimkinks/kotlinformat/gradle/bin")
  }
}

tasks.test {
  systemProperty("kotlinformat.version", version)
}
