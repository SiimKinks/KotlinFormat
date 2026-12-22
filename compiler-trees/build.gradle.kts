plugins {
  alias(libs.plugins.kotlin.jvm)
  application
}

dependencies {
  implementation(libs.kotlin.compiler.embeddable)
}

application {
  mainClass = "com.siimkinks.kotlinformat.CompilerTreesKt"
}
