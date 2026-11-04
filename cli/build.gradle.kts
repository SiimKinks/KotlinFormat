plugins {
  alias(libs.plugins.kotlin.jvm)
  application
}

dependencies {
  implementation(project(":core"))
}

application {
  applicationName = "kotlinformat"
  mainClass = "com.siimkinks.kotlinformat.cli.MainKt"
}
