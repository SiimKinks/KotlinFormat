package com.example

public error object NotFound

error class NetworkError(val code: Int)

typealias Failure = NotFound | NetworkError

fun find(id: Long): User | NotFound = users[id] ?: NotFound

suspend fun load(
  id: Long,
  refresh: Boolean
): User | NotFound | NetworkError = repository.load(id, refresh)

fun nameOf(id: Long) = find(id)|.name

fun domainOf(id: Long): String | NotFound = find(id)
  |.contact
  |.email
  .substringAfter('@')

fun describe(
  result: User | NotFound,
  render: (User | NotFound) -> String,
  others: List<User | NotFound>
) = when (result) {
  is User -> render(result)
  is NotFound -> "nothing"
}

fun invoiceAddressOf(id: Long) = customerRepository
  .find(id)
  |.invoices(year = 2026)
  |.latest()
  |.billingAddress(includeCountry = true)

fun wrapped(
  id: Long,
  block: (User) -> Unit
): ((User) -> Unit)? | NotFound {
  val fallback: Int | NotFound = 1
}
