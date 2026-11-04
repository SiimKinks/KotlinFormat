package com.siimkinks.kotlinformat

/**
 * How far `redundantType` trusts the formatter's view of an expression's type. The formatter has no type information,
 * so each level beyond [LITERALS] can change a declaration's type when the declared type is not what the expression
 * infers to. Each level includes the ones before it.
 */
public enum class TypeInference {
  /** Only literals of exactly the declared type, such as `val retries: Int = 3`. Always safe. */
  LITERALS,

  /**
   * Also calls whose name says what they create: constructors of exactly the declared type, such as
   * `val parser: Parser = Parser()`, and Kotlin's collection factories, such as `val items: List<String> = emptyList()`.
   * For generic calls, the declared type arguments move onto the call: `val items = emptyList<String>()`. Files that
   * could shadow the name are skipped: ones declaring or explicitly importing a function with that name, declaring
   * an `invoke` operator, or using `*` imports. A shadowing function elsewhere in the same package would still be
   * trusted.
   */
  NAMED_CALLS,

  /**
   * Also other calls, chains and references assigned to a `val` or returned from a function, such as
   * `val names: List<String> = users.map(User::name)`. A declared supertype is replaced by the inferred type.
   * Expressions whose type may come from the declared type, such as `emptyList()`, are never changed.
   */
  EXPRESSIONS
}
