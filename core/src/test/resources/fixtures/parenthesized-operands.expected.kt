fun pairs() {
  val expected = mapOf(
    "invalid" to (
      Result(
        exitCode = 2,
        out = "",
        err = "$config:2: `indent` is set more than once\n"
      ) to UNFORMATTED
    ),
    "short" to (first to second),
    "lambda" to (
      queryDispatcher to { connection ->
        authorNames(connection)
          .observe()
          .runQuery()
      }
    )
  )
}

fun firstOperands() {
  send(
    (
      Flux.just("O", "#")
        .awaitFirstOrNull()
        ?: "!"
    ) + "K"
  )
  val sum = (
    Flux.just("O", "#")
      .awaitFirstOrNull()
      ?: "!"
  ) + secondOperand +
      thirdOperand
  val flat = (first + second) * third
  val tail = (
    Flux.just("O", "#")
      .awaitFirstOrNull()
      ?: "!"
  ) +
      someVeryLongReceiverName
        .someVeryLongPropertyName
        .anotherVeryLongPropertyName
        .lastPropertyInTheChain
        .andAnotherOneHere
}
