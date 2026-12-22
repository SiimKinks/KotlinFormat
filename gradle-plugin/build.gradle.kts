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
  useJUnitPlatform()
  systemProperty("kotlinformat.version", version)
}

java {
  withSourcesJar()
}

publishing {
  repositories {
    val publishUrl = providers.gradleProperty("publishUrl").orNull
    if (publishUrl != null) {
      maven {
        name = "custom"
        url = uri(publishUrl)
        val publishUsername = providers
          .gradleProperty("publishUsername")
          .orNull
        if (publishUsername != null) {
          credentials {
            username = publishUsername
            password = providers.gradleProperty("publishPassword").orNull
          }
        }
      }
    }
  }
  publications
    .withType<MavenPublication>()
    .matching { it.name == "pluginMaven" }
    .configureEach {
      artifactId = pomProperty("POM_ARTIFACT_ID")
      pom {
        name = pomProperty("POM_NAME")
        description = pomProperty("POM_DESCRIPTION")
        url = pomProperty("POM_URL")
        licenses {
          license {
            name = pomProperty("POM_LICENSE_NAME")
            url = pomProperty("POM_LICENSE_URL")
          }
        }
        scm {
          url = pomProperty("POM_SCM_URL")
          connection = pomProperty("POM_SCM_CONNECTION")
          developerConnection = pomProperty("POM_SCM_DEV_CONNECTION")
        }
        developers {
          developer {
            id = pomProperty("POM_DEVELOPER_ID")
            name = pomProperty("POM_DEVELOPER_NAME")
          }
        }
      }
    }
}

fun pomProperty(name: String) = property(name).toString()
