import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import java.io.ByteArrayOutputStream

plugins {
  base
  `jvm-toolchains`
  alias(libs.plugins.kotlin.jvm) apply false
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
  formatter(project(":cli"))
}

// The repository is formatted by the formatter built from these sources, so a layout change and the sources it
// reformats land together. The formatter's own cache is keyed by its version, which a layout change doesn't bump, so
// these tasks run without it and rely on Gradle's up-to-date check instead.
fun JavaExec.runsFormatter(vararg options: String) {
  classpath = formatter
  mainClass = "com.siimkinks.kotlinformat.cli.MainKt"
  javaLauncher = javaToolchains.launcherFor {
    languageVersion = JavaLanguageVersion.of(
      libs.versions.java.version.get().toInt()
    )
  }
  jvmArgs(
    "-XX:TieredStopAtLevel=1",
    "-Dfile.encoding=UTF-8",
    "-Dstdout.encoding=UTF-8",
    "-Dstderr.encoding=UTF-8"
  )
  workingDir = layout.projectDirectory.asFile
  args("--no-cache", *options, ".")
}

val format = tasks.register<JavaExec>("format") {
  group = "formatting"
  description = "Formats every Kotlin file in the repository with the formatter built from these sources."
  runsFormatter()
}

val formatCheck = tasks.register<JavaExec>("formatCheck") {
  group = "verification"
  description = "Fails if a Kotlin file in the repository is not formatted."
  runsFormatter("--check")
  inputs
    .files(
      fileTree(layout.projectDirectory) {
        include("**/*.kt", "**/*.kts", "**/.kotlinformat")
        exclude("**/build/**", "**/.*/**/*")
      }
    )
    .withPathSensitivity(PathSensitivity.RELATIVE)
  outputs.upToDateWhen { true }
  mustRunAfter(format)
  isIgnoreExitValue = true
  doFirst {
    (this as JavaExec).errorOutput = ByteArrayOutputStream()
  }
  doLast {
    this as JavaExec
    when (val exitCode = executionResult.get().exitValue) {
      0 -> Unit
      1 -> throw GradleException("The files listed above are not formatted. To fix, run: ./gradlew format")
      else -> throw GradleException(
        errorOutput
          .toString()
          .trim()
          .ifEmpty { "kotlinformat exited with code $exitCode" }
      )
    }
  }
}

tasks.check {
  dependsOn(formatCheck)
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
