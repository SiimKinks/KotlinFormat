package com.example.calls

fun examples() {
  whenever(it.search(any()))
    .thenReturn(Single.fromCallable { response })
  gateway
    .searchTransactionsForAccount(
      accountId = accountId,
      keyword = keyword
    )
    .test()
    .assertResult(QueryResult.Success)
  val names = users
    .filter { it.active }
    .map(User::name)
  val long = it
    .map { it.name }
    .toList()
  it.map { it.name }
    .toList()
  println("hello")
  render(title = "Report")
  val result = compute(
    firstArgument,
    secondArgument,
    thirdArgument,
    fourthArgument,
    fifthArgument,
    sixthArgument
  )
  listOf(1, 2, 3).forEach { value ->
    println(value)
    println(value * 2)
  }
  user?.let {
    save(it)
  }
  run {}
  items.forEach { item -> }
  items.fold(0) { acc, item -> acc + item.count }
  items.map { (key, value) -> key }
  items.forEach label@{
    if (it.skip) return@label
    process(it)
  }
  callback { // explain
    work()
  }
  configure(name = "x")
  val query = """
    SELECT *
      FROM t
  """.trimIndent()
  execute(query, *arguments)
  return builder
    .withName(name)
    .withAge(age)
    .build()
}

fun fail(): Nothing = throw IllegalStateException(message())
