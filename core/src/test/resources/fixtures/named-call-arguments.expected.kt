class Factories {
  private val ids = listOf(1, 2)
  private val tags = mutableSetOf("a")
  private val limits = mapOf("a" to 1, "b" to 2)
  private val longs = listOf<Long>(1, 2)
  private val numbers = mutableListOf<Number>(1, 2)
  private val optional = mutableListOf<String?>("a")
  private val users = listOf<User>(user)
  private val actions = listOf<() -> Unit>(::reset)
  private val mixed = listOf<Any>(1, "a")
  private val spread = listOf<Int>(*values)
}
