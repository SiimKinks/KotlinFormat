val sourcesJar = register<Jar>("sourcesJar") {
  archiveClassifier.set("sources")
  from(sourceSets.main.get().allSource)
}
.get()
.archiveFile
.get()
.asFile

val sourcesPath = register<Jar>("sourcesJar") {
  archiveClassifier.set("sources")
}
.get()
.archiveFile
.get()
.asFile
.absolutePath
.removeSuffix(".jar")

register("printVersion") {
  doLast {
    println(version)
  }
}
.configure {
  group = "help"
}
