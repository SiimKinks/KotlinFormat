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

  testImplementation(project(":core"))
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

tasks.test {
  providers
    .gradleProperty("kotlinformat.testExecutable")
    .orNull
    ?.let { path ->
      val executable = rootProject.file(path)
      inputs.file(executable)
      systemProperty(
        "kotlinformat.testExecutable",
        executable.absolutePath
      )
    }
  val classpath = formatter.incoming.files
  inputs
    .files(classpath)
    .withNormalizer(ClasspathNormalizer::class)
  jvmArgumentProviders.add(
    CommandLineArgumentProvider {
      listOf("-Dkotlinformat.classpath=${classpath.asPath}")
    }
  )
}
