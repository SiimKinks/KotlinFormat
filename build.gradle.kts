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
      // A `when` over types compiles to an `instanceof` chain instead of an invokedynamic type switch. The CLI runs on
      // C1 only, which executes a type switch as a chain of method handle guards, several times slower.
      compilerOptions.freeCompilerArgs.add("-Xwhen-expressions=inline")
    }
  }

  pluginManager.withPlugin("maven-publish") {
    extensions.configure<JavaPluginExtension> {
      withSourcesJar()
    }
    val publicationName = when {
      pluginManager.hasPlugin("java-gradle-plugin") -> "pluginMaven"
      else -> "mavenJava"
    }
    extensions.configure<PublishingExtension> {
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
      publications {
        if (publicationName == "mavenJava") {
          create<MavenPublication>(publicationName) {
            from(components["java"])
          }
        }
        withType<MavenPublication>()
          .matching { it.name == publicationName }
          .configureEach {
            artifactId = pomProperty("POM_ARTIFACT_ID")
            pom {
              name = pomProperty("POM_NAME")
              description = pomProperty("POM_DESCRIPTION")
              url = pomProperty("POM_URL")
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
    }
  }

  pluginManager.withPlugin("java") {
    val templates = layout.projectDirectory.dir("src/main/templates")
    if (templates.asFile.isDirectory) {
      val version = project.version.toString()
      val expandTemplates = tasks.register<Copy>("expandTemplates") {
        inputs.property("version", version)
        from(templates)
        expand(mapOf("version" to version))
        into(layout.buildDirectory.dir("generated/templates"))
      }
      extensions.configure<SourceSetContainer> {
        named("main") {
          resources.srcDir(expandTemplates)
        }
      }
    }
  }

  tasks.withType<Test>().configureEach {
    useJUnitPlatform()
  }
}

fun Project.pomProperty(name: String) = property(name).toString()

tasks.named<Wrapper>("wrapper") {
  gradleVersion = "9.9.1"
  distributionUrl = "https://services.gradle.org/distributions/gradle-$gradleVersion-all.zip"
}
