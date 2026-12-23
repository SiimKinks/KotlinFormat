expect class BeforeComma() : First // why first
, Second

expect class InlineBeforeComma() : First /* why first */, Second

fun typeArgument(): ArrayList<
  Byte // unsigned
> = TODO()

fun firstTypeArgument(): ArrayList< // unsigned
  Byte
> = TODO()

class SuperTypeArgument<T>(size: Int) : BaseCache<
  T // cached
>(size)

class LastTypeArgument(
  context: ActionOnSaveContext
) : BackedByOwnConfigurable<KotlinformatConfigurable, AnotherConfigurable, Third /* last */>()

fun annotated(): @Suppress(
  "unused" // why unused
) Unit {
  work()
}

fun blockCommentAfterLastComma(
  first: Int,
  second: Int // why second
  /* Stays too. */
) {}

context(scope: Scope)
/* documents the function */
fun contextual() {}

public /** Documented. */
/* and explained */
fun documented() {}

external /** Documented. */
class Handle {
  /** The id. */
  val id: Int
}

enum class Entries {
  /* the first */ // entry
  FIRST
}

val action =
    // explains the function
    fun(value: Int) {
      work(value)
    }

val condition: Boolean = /* why */ state is IllegalStateException &&
    state
      .message
      ?.contains("a message that is missing")
      ?: false

val annotatedInitializer = /* why */
    @Suppress("DEPRECATION")
    readOld()

fun documentedItem(first: Int /** why first */, second: Int) {}

class Members {
  /* the first member */
  val first = 1

  val second = 2
}

val both = first && // before the operator
    // after the operator
    second

val parenthesizedThen = (
  if (ready) { // when ready
    1
  } else {
    2
  }
)

val parenthesizedElse = (
  if (ready) {
    1 // when ready
  } else {
    2
  }
)

var typed: Int = 0
  set(value /* new */) {
    log(value)
  }

val lambda = run { // explains the lambda
  fun local() {}
  local()
}

val lambdaWithTwoComments = run { // explains the lambda
  // explains the function
  fun local() {}
  local()
}

val lambdaWithCopiedFunction = run { // explains the lambda
  fun local() // copied through
  {}
  local()
}

fun statements(): Int {
  val (name // the name
  , age) = person
  (
    fun() {} // called at once
    .invoke()
  )
  (
    fun named() {} // never called
  )
  class Local
  // not the class body
  UPDATE TABLE SERIES SET (SERIES.LAST_BOOK to SERIES.FIRST_BOOK) WHERE (SERIES.LAST_BOOK IS_NOT SERIES.FIRST_BOOK)
  if (outer) {
    if (inner) {
      work()
    } else {
      if (other) work()
    } // the outer branch
  } else {
    stop()
  }
  when (val current = lists.singleOrNull() // the current list
  ) {
    null -> stop()
  }
  return 1
}
