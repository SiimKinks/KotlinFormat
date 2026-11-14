package demo

fun render(user: User) = Text(text = user.name, color = Color.Black)

fun configure() {
  connect(host = "localhost", port = 8080)
  connect(
    host = configuration.databaseHost,
    port = configuration.databasePort,
    timeout = configuration.connectionTimeout
  )
}
