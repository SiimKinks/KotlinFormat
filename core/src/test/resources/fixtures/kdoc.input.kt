/** Single line. */
class A

/**
    * Misaligned continuation.
  *   @param x the value
*/
fun misaligned(x: Int) = x

/** Starts on the first line
 * and continues here. */
fun mixed() = Unit

/**
 * This is a very long KDoc line that goes well beyond the one hundred and twenty character limit of the formatter config.
 *
 *
 * Two blank lines above.
 * @param a first
 * @return   something
 */
fun long(a: Int) = a

/**
 Continuation without stars.
 */
fun noStars() = Unit

class B {
      /**
       * Indented in class.
       */
  fun inside() = Unit
}

class Repository {
  /**
   * Loads users. Supported sources are listed below, and the loader picks the first one that is available at the time of the call.
   * - `local` cache, which is fast but may be stale when the remote changed recently and the sync job hasn't run yet
   * - remote
   *   continuation of remote
   *
   * ```kotlin
   * val   users = repository.load(   force = true)
   * ```
   *
   *     indented   code
   *
   * | a | b |
   * |---|---|
   * # Heading
   * Use `load(force =   true)` to skip the cache, see [Repository.load] and the long link https://example.com/a/very/long/path/that/goes/on/and/on/forever/and/ever/and/ever/and/ever
   * @param force whether to skip the cache even when it is fresh, which is useful in tests and when the user pulls to refresh
   * @throws IOException when it fails
   */
  fun load(force: Boolean) = Unit

  fun save(
    /** The user to save. */
    user: User,
    overwrite: Boolean
  ) = Unit
}

/******************
 * Banner comment *
 ******************/
fun banner() = Unit

/** Unclosed `code span spans
 * lines */
fun span() = Unit

/***/
fun empty() = Unit

/** * Star after the opening. */
fun star() = Unit

/**
 * 1. First numbered item that is long enough to wrap past the line limit when it is filled into one single paragraph line here.
 * 2. Second
 *
 * Paragraph after the list.
 *
 * @param a first
 *
 * @param b second
 */
fun numbered(a: Int, b: Int) = Unit
