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
