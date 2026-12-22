package demo

/**
 * Loads the user with the given id from the cache, or from
 * the network when the cache has no fresh copy of it.
 */
fun load(id: String, cache: Cache, api: Api): User? = cache
  .get(id)
  ?: api
    .fetch(id)
    ?.also {
      cache.put(id, it)
    }

fun render(user: User) = Text(
  user.name,
  Color.Black,
  14.sp,
  FontWeight.Bold
)

val names = users
  .filter { it.active }
  .map(User::name)

val label = if (user.isAdmin) "administrator" else "user"

val role = if (user.isAdministrator) {
  "administrator"
} else {
  "regular user"
}
