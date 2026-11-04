class Factories {
  private val ids: List<Int> = listOf(1, 2)
  private val tags: MutableSet<String> = mutableSetOf("a")
  private val limits: Map<String, Int> = mapOf("a" to 1, "b" to 2)
  private val longs: List<Long> = listOf(1, 2)
  private val numbers: MutableList<Number> = mutableListOf(1, 2)
  private val optional: MutableList<String?> = mutableListOf("a")
  private val users: List<User> = listOf(user)
  private val actions: List<() -> Unit> = listOf(::reset)
  private val mixed: List<Any> = listOf(1, "a")
  private val spread: List<Int> = listOf(*values)
}
