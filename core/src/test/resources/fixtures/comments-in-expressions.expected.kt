package com.example.comments

class Service(
  private val repository: Repository, // the repository
  private val clock: Clock
) {
  fun call() {
    save(
      user, // why user
      overwrite = true
    )
    val y = compute(/* inline */ a, b /* after */)
    listOf(
      1, // one
      2
    )
    listOf(
      // first
      1,
      2 // two
    )
    convert(/* source */ input, /* target */ Output::class)
    foo( // why
      a
    )
  }
}

fun chains() {
  val total = items
    .filter { it.active } // filter first
    .count()
  val t2 = items
    // own line
    .filter { it }
    .map { it.name }
  val x = a && // left
      b
  val z = a && /* inline */ b
  val y = a
    ?: // elvis
    b
  val w = a // why a
    ?: b
}

fun <T> /* explanation */ convert(
  value: T,
  /* target */ type: KClass<T>
): T = TODO()

fun commentsLeadingOperands() {
  val sum = firstOperandWithAVeryLongNameToFillTheLine.andSomeMoreOfItToMakeItLongEnough +
      /* why */ secondOperandWithAVeryLongNameToFill
  val both =
      firstOperandWithAVeryLongNameToFillTheLine.andSomeMoreOfItToMakeItLongEnough &&
      /* why */ secondOperandWithAVeryLongNameToFill
  val short = first + /* why */ second
  val fallback = first ?: /* why */ second
  val mixed = firstOperandWithAVeryLongNameToFillTheLine.andSomeMoreOfItToMakeItLongEnough + // end
      /* why */
      secondOperandWithAVeryLongNameToFill
}
