package demo

class Repository(
    private val api: Api,
    private val cache: Cache,
    private val dispatcher: CoroutineDispatcher
) : Source {
    fun load(id: String): User? = api
        .users()
        .filter { it.active }
        .firstOrNull { it.id == id }

    fun save(user: User) {
        if (user.active) {
            api.save(
                user,
                overwrite = true,
                notify = false
            )
        }
        when (user.role) {
            Role.ADMIN -> audit(user)
            else -> cache.put(user.id, user)
        }
        val total = user.orders.sumOf { it.amount } +
            user.refunds.sumOf { it.amount } +
            user.credits.sumOf { it.amount }
    }
}
