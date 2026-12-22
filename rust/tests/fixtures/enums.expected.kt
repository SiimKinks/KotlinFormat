enum class Names {
  FIRST,
  SECOND,
  THIRD
}

enum class WrittenDown {
  FIRST,
  SECOND
}

private enum class Single {
  ONLY
}

enum class Spaced {
  FIRST,
  SECOND,

  THIRD
}

enum class Arguments(
  val value: String,
  val weight: Int = 0
) {
  NORMAL("normal"),
  HIGH("high", weight = 1),
  NONE()
}

enum class LongArguments(
  val capacity: Int,
  val description: String,
  val viaBroadcast: Boolean = false
) {
  BUFFERED_10_BROADCAST(10, "BufferedBroadcastChannel(10)", viaBroadcast = true),
  CONFLATED_BROADCAST(
    capacity = Channel.CONFLATED,
    description = "A description that is long enough to break this entry",
    viaBroadcast = true
  )
}

enum class NamedArguments(
  val first: List<Template>,
  val second: List<Template> = emptyList()
) {
  ONE(first = listOf(FirstTemplate(), SecondTemplate())),
  TWO(
    first = listOf(FirstTemplate()),
    second = listOf(SecondTemplate())
  ),

  THREE(first = emptyList())
}

enum class Lambdas(val create: (Int) -> Dispatcher) {
  SHORT({ 100 }),
  NAMED({ parallelism -> parallelism * 10 }),
  CALLS(
    { parallelism ->
      ForkJoinPool(parallelism)
        .asCoroutineDispatcher()
    }
  ),
  MANY(
    { parallelism ->
      CoroutineScheduler(
        corePoolSize = parallelism,
        maxPoolSize = parallelism
      )
      .asCoroutineDispatcher()
    }
  )
}

enum class Bodies {
  MAIN {
    override fun invoke(context: Context): Context = context.minusKey(Job)
  },
  DEFAULT {
    override fun invoke(context: Context): Context = Dispatchers.Default
  },

  EMPTY,
  WITH_ARGUMENTS(1) {
    val first = 1

    override fun invoke(context: Context): Context = context
  };

  abstract operator fun invoke(context: Context): Context
}

enum class Members(val s: String) {
  FIRST("first"),
  LAST("last");

  val property = 1

  override fun toString(): String = s

  companion object {
    fun parse(value: String) = entries.first { it.s == value }
  }
}

enum class CommaThenSemicolon {
  FIRST,
  SECOND;

  fun next() = SECOND
}

enum class OnlySemicolon {
  FIRST
}

enum class CommaAndSemicolon {
  FIRST,
  SECOND
}

enum class CommentBeforeSemicolon {
  FIRST,
  SECOND // Before the semicolon.
}

enum class BlockCommentBeforeSemicolon {
  FIRST,
  SECOND /* Before the semicolon. */
}

enum class CommentAfterSemicolon {
  FIRST,
  SECOND // After the semicolon.
}

enum class NoEntries {
  ;

  fun next() = 1
}

enum class NoEntriesCommented {
  ; // No entries.

  val value = 1
}

enum class DoubledSemicolon {
  FIRST;

  fun next() = FIRST
}

enum class OwnLineSemicolon {
  FIRST,
  SECOND;

  fun next() = SECOND
}

enum class Documented {
  /** The first. */
  FIRST,
  /** The second. */
  SECOND,

  @Deprecated("Old")
  THIRD,
  @Suppress("A")
  @Deprecated("Old")
  FOURTH(1)
}

enum class Comments { // Opening.
  // Own line, first.
  FIRST, // After a comma.
  SECOND /* Before a comma. */,

  // Own line, with a blank line above.
  THIRD; // After a semicolon.

  // Above a member.
  val value = 1
}

enum class CommentOnLast {
  FIRST,
  SECOND // No comma.
  // Own line, last.
}

enum class CommentBeforeComma {
  FIRST   // Stays with its comma, so the body is copied.
  , SECOND
}

class Nested {
  enum class Inner(val a: Int) : Marker, Other by delegate {
    FIRST(1),
    SECOND(2)
  }
}

enum class CommaThenModifier {
  FIRST {
    override fun next() = FIRST
  };

  abstract fun next(): CommaThenModifier
}
