import java.io.ByteArrayOutputStream
import java.lang.reflect.Modifier
import java.net.URLClassLoader
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

plugins {
  alias(libs.plugins.kotlin.jvm)
  application
  `maven-publish`
}

dependencies {
  implementation(project(":core"))

  testImplementation(platform(libs.junit.bom))
  testImplementation(libs.junit.jupiter)
  testImplementation(libs.truth)
  testRuntimeOnly(libs.junit.platform.launcher)
}

application {
  applicationName = "kotlinformat"
  mainClass = "com.siimkinks.kotlinformat.cli.MainKt"
  applicationDefaultJvmArgs = listOf("-XX:TieredStopAtLevel=1")
}

tasks.test {
  useJUnitPlatform {
    excludeTags("native")
  }
}

// Files with syntax errors are read by the compiler's PSI parser, which creates each syntax element through the
// constructor that takes its tree node, found by reflection. A native executable can only call the ones listed in its
// reflection metadata, so this lists every such class in the compiler, for `nativeImage` only. The rest of the metadata
// is in src/main/resources/META-INF/native-image.
val syntaxElementMetadata = tasks.register("syntaxElementMetadata") {
  description = "Lists the compiler's syntax element constructors in the native executable's reflection metadata."
  val classpath = files(configurations.runtimeClasspath)
  val output = layout.buildDirectory.dir("generated/syntaxElementMetadata")
  inputs.files(classpath)
  outputs.dir(output)
  doLast {
    val jars = classpath.files.filter(File::isFile)
    val treeNodeName = "org.jetbrains.kotlin.com.intellij.lang.ASTNode"
    val syntaxElement = Regex("org/jetbrains/kotlin/(psi|kdoc/psi/impl)/[^/$]+\\.class")
    val names = URLClassLoader(
      jars.map { it.toURI().toURL() }.toTypedArray(),
      ClassLoader.getPlatformClassLoader()
    )
    .use { loader ->
      val treeNode = loader.loadClass(treeNodeName)
      jars.asSequence()
        .flatMap { jar ->
          ZipFile(jar).use { zip ->
            zip.entries()
              .asSequence()
              .map(ZipEntry::getName)
              .toList()
          }
        }
        .filter(syntaxElement::matches)
        .map { it.removeSuffix(".class").replace('/', '.') }
        .filter { name ->
          val type = loader.loadClass(name)
          !Modifier.isAbstract(type.modifiers) &&
              type.constructors.any { it.parameterTypes.contentEquals(arrayOf(treeNode)) }
        }
        .sorted()
        .toList()
    }
    val constructor = """{"name": "<init>", "parameterTypes": ["$treeNodeName"]}"""
    val entries = names.flatMap { name ->
      listOf(
        """{"type": "$name", "methods": [$constructor]}""",
        """{"type": "$name[]"}"""
      )
    }
    val file = output
      .get()
      .file("META-INF/native-image/com.siimkinks.kotlinformat/cli-syntax-elements/reachability-metadata.json")
      .asFile
    file.parentFile.mkdirs()
    file.writeText("{\"reflection\": [\n  ${entries.joinToString(",\n  ")}\n]}\n")
  }
}

// Optional and not part of `build`: Gradle downloads Oracle GraalVM for it unless a matching one is installed.
// `bin/native-image` is a link to the launcher used here, and Gradle unpacks links as empty files.
val graalVm = javaToolchains.launcherFor {
  languageVersion = libs
    .versions
    .graalvm
    .map(JavaLanguageVersion::of)
  vendor = JvmVendorSpec.ORACLE
  nativeImageCapable = true
}

fun Exec.buildNativeImage(
  output: Provider<RegularFile>,
  options: Provider<List<String>>
) {
  val classpath = files(
    tasks.jar,
    configurations.runtimeClasspath,
    syntaxElementMetadata
  )
  val mainClass = application.mainClass
  val graalVm = graalVm
  inputs.files(classpath)
  inputs.property(
    "graalVm",
    graalVm.map { it.metadata.javaRuntimeVersion }
  )
  outputs.file(output)
  argumentProviders += CommandLineArgumentProvider {
    listOf(
          "-cp",
          classpath.asPath,
          "--no-fallback",
          "-o",
          output.get().asFile.path
        ) +
        options.get() +
        mainClass.get()
  }
  doFirst {
    executable = graalVm
      .get()
      .metadata
      .installationPath
      .file("lib/svm/bin/native-image")
      .asFile
      .path
    output.get().asFile.parentFile.mkdirs()
  }
}

val instrumentedNativeImage = tasks.register<Exec>("instrumentedNativeImage") {
  description = "Builds a native executable that records which code runs, for `nativeImage -Ppgo`."
  buildNativeImage(
    output = layout.buildDirectory.file("pgo/kotlinformat-instrumented"),
    options = provider {
      listOf("--pgo-instrument")
    }
  )
}

val profileSources = tasks.register<Sync>("profileSources") {
  description = "Collects the Kotlin sources that the native executable's profile is recorded on."
  from(
    rootProject
      .layout
      .projectDirectory
      .dir("core/src/test/resources/fixtures")
  ) {
    into("samples")
  }
  listOf("core", "cli").forEach { module ->
    from(rootProject.layout.projectDirectory.dir("$module/src")) {
      include("*/kotlin/**")
      into(module)
    }
  }
  into(layout.buildDirectory.dir("pgo/sources"))
}

val nativeImageProfile = tasks.register<Exec>("nativeImageProfile") {
  description = "Records the profile for `nativeImage -Ppgo` by formatting this repository's sources and fixtures."
  val instrumented = instrumentedNativeImage.map { it.outputs.files.singleFile }
  val sources = profileSources.map(Sync::getDestinationDir)
  val profile = layout.buildDirectory.file("pgo/kotlinformat.iprof")
  inputs.file(instrumented)
  inputs.dir(sources)
  outputs.file(profile)
  isIgnoreExitValue = true
  argumentProviders += CommandLineArgumentProvider {
    listOf(
      "--no-cache",
      "--check",
      sources.get().path,
      "-XX:ProfilesDumpFile=${profile.get().asFile.path}"
    )
  }
  doFirst {
    executable = instrumented.get().path
    standardOutput = ByteArrayOutputStream()
    errorOutput = ByteArrayOutputStream()
  }
  doLast {
    val status = executionResult.get().exitValue
    check(status <= 1) { "The instrumented executable failed with exit status $status" }
  }
}

val nativeImage = tasks.register<Exec>("nativeImage") {
  description = "Builds the CLI as a native executable with Oracle GraalVM. -Ppgo optimizes it with a recorded profile."
  group = "distribution"
  val profile = nativeImageProfile.map { it.outputs.files.singleFile }
  val profiled = providers.gradleProperty("pgo").isPresent
  if (profiled) inputs.file(profile)
  buildNativeImage(
    output = layout.buildDirectory.file("native/kotlinformat"),
    options = provider {
      when {
        profiled -> listOf("--pgo=${profile.get().path}")
        else -> emptyList()
      }
    }
  )
}

tasks.register<Test>("nativeImageTest") {
  description = "Checks that the native executable formats the fixtures like the command line on the JVM."
  group = "verification"
  testClassesDirs = sourceSets.test.get().output.classesDirs
  classpath = sourceSets.test.get().runtimeClasspath
  useJUnitPlatform {
    includeTags("native")
  }
  val executable = nativeImage.map { it.outputs.files.singleFile }
  val fixtures = project(":core")
    .layout
    .projectDirectory
    .dir("src/test/resources/fixtures")
  inputs.file(executable)
  inputs.dir(fixtures)
  jvmArgumentProviders += CommandLineArgumentProvider {
    listOf(
      "-Dkotlinformat.native=${executable.get().path}",
      "-Dkotlinformat.fixtures=${fixtures.asFile.path}"
    )
  }
}
