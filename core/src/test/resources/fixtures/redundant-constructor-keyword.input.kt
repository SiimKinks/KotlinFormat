package fixtures

class Plain constructor(x: Int)

class Generic<T : Any> constructor(value: T) : Base(value), Closeable

class Multiline constructor(
  private val database: Database,
  private val cache: Cache
) : Repository(database)

/** Keeps its doc. */
class Documented constructor(val id: Long)

class Injected @Inject constructor(private val api: Api)

class Hidden private constructor(val value: Int)

class Internal internal constructor(val value: Int)

actual class Platform actual constructor(val name: String)

class CommentBefore /* why */ constructor(val value: Int)

class CommentAfter constructor /* why */ (val value: Int)

class Secondary(val value: Int) {
  constructor(text: String) : this(text.toInt())
}
