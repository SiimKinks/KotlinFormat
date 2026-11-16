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

// The parser creates each syntax element through the constructor that takes its tree node, found by reflection. A
// native executable can only call the ones listed in its reflection metadata, so this lists every such class in the
// compiler, for `nativeImage` only. The rest of the metadata is in src/main/resources/META-INF/native-image.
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
      jars
        .map { it.toURI().toURL() }
        .toTypedArray(),
      ClassLoader.getPlatformClassLoader()
    ).use { loader ->
      val treeNode = loader.loadClass(treeNodeName)
      jars
        .asSequence()
        .flatMap { jar ->
          ZipFile(jar).use { zip ->
            zip
              .entries()
              .asSequence()
              .map(ZipEntry::getName)
              .toList()
          }
        }
        .filter(syntaxElement::matches)
        .map {
          it
            .removeSuffix(".class")
            .replace('/', '.')
        }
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
val nativeImage = tasks.register<Exec>("nativeImage") {
  description = "Builds the CLI as a native executable with Oracle GraalVM's native-image."
  group = "distribution"
  val classpath = files(tasks.jar, configurations.runtimeClasspath, syntaxElementMetadata)
  val output = layout.buildDirectory.file("native/kotlinformat")
  val mainClass = application.mainClass
  val graalVm = javaToolchains.launcherFor {
    languageVersion = libs.versions.graalvm.map(JavaLanguageVersion::of)
    vendor = JvmVendorSpec.ORACLE
    nativeImageCapable = true
  }
  inputs.files(classpath)
  inputs.property("graalVm", graalVm.map { it.metadata.javaRuntimeVersion })
  outputs.file(output)
  argumentProviders += CommandLineArgumentProvider {
    listOf(
      "-cp",
      classpath.asPath,
      "--no-fallback",
      "-o",
      output.get().asFile.path,
      mainClass.get()
    )
  }
  doFirst {
    executable = graalVm
      .get()
      .metadata.installationPath
      .file("lib/svm/bin/native-image")
      .asFile.path
    output
      .get()
      .asFile.parentFile
      .mkdirs()
  }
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
  val fixtures = project(":core").layout.projectDirectory.dir("src/test/resources/fixtures")
  inputs.file(executable)
  inputs.dir(fixtures)
  jvmArgumentProviders += CommandLineArgumentProvider {
    listOf(
      "-Dkotlinformat.native=${executable.get().path}",
      "-Dkotlinformat.fixtures=${fixtures.asFile.path}"
    )
  }
}
