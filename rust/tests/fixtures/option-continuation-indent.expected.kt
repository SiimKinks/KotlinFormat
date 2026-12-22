package demo

class Repository(
  private val api: Api
) : Source,
        Closeable,
        Comparable<Repository>,
        CoroutineScope by MainScope(),
        Cache {
  val ready = api.isConnected &&
          api.isAuthenticated &&
          cache.isWarm &&
          dispatcher.isActive &&
          !closed &&
          !cancelled &&
          !paused

  fun <T> load(
    id: String
  ): T where T : Comparable<T>,
             T : Serializable,
             T : Cloneable,
             T : AutoCloseable,
             T : Any = api.load(id)

  val total = user.orders.sumOf { it.amount } +
          user.refunds.sumOf { it.amount } +
          user.credits.sumOf { it.amount } +
          user.bonus

  val description: String =
          "Repository for ${api.name} with ${cache.size} cached entries and ${listeners.size} listeners"
}
