fun single(value: String) {}

fun sum(a: Int, b: Int) = a + b

fun copy(source: Path, target: Path) {
  transfer(source, target)
}

override fun equals(left: Any?, right: Any?): Boolean = left == right

fun short(
  a: Int,
  b: String = "x"
) {}

fun annotated(
  @Named("x") value: String,
  vararg rest: Int
) {}

class Point(
  val x: Int,
  val y: Int
)

fun retry(
  times: Int,
  block: () -> Unit
) {}

fun optionalCallback(
  times: Int,
  callback: (() -> Unit)?
) {}

fun trailing(a: Int, b: Int) {}

fun singleTrailing(a: Int) {}

class BlockBodies {
  override fun dispatchYield(
    context: CoroutineContext,
    block: Runnable
  ) {
    dispatch(context, block)
  }

  protected fun <A> action(
    binder: ViewActionBinder<V, A>
  ): Observable<A> {
    log(binder)
    return binder.actions
  }

  fun dispatch(context: CoroutineContext, block: Runnable) {
    block.run()
  }
}

class WhereClauses {
  fun <T> describeAccountStateForUserr(
    identifier: T,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ): String where T : Comparable<T> {
    foo()
  }

  fun <T> describeAccountStateForUserr(
    identifier: T,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ): String where T : Comparable<T> = repository.loadProfile(identifier, forceRefresh, timeoutMillis)

  fun <T> describeAccountStateForUserr(
    identifier: T,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ): String where T : Comparable<T> = repository
    .loadProfile(identifier)
    .withRefresh(forceRefresh)
    .single()

  fun <T> describeAccountStateForUserr(
    identifier: T,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ): String where T : Comparable<T> = when (identifier) {
    1L -> "one"
    else -> "other"
  }

  fun <T> describeAccountStateForUserr(
    identifier: T,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ): Boolean where T : Comparable<T> = identifier.isPresent &&
      forceRefresh &&
      timeoutMillis > 0

  fun <T> describe(identifier: T): String where T : Comparable<T> {
    foo()
  }

  fun <T> describeAccountStateForUserr(
    identifier: T,
    forceRefresh: Boolean
  ): String where T : Comparable<T>,
                  T : CharSequence,
                  T : Serializable {
    foo()
  }

  fun <T> describeAccountStateForUserrWithAVeryLongNameThatNeverFits(): String
      where T : Comparable<T>,
            T : CharSequence {
    foo()
  }

  fun <T> describeAccountStateForUserrWithAVeryLongNameThatNeverFits(): String where T : Comparable<T> = repository
    .loadProfile(identifier, forceRefresh, timeoutMillis)

  private fun <T> ThreadSafeHeap<T>.none(
    predicate: (T) -> Boolean
  ) where T : ThreadSafeHeapNode,
          T : Comparable<T> = find(predicate) == null

  fun <T> load(
    identifier: T,
    refresh: Boolean = false
  ): String where T : Comparable<T>,
                  T : CharSequence {
    foo()
  }

  fun <T> load(
    identifier: T,
    refresh: Boolean = false
  ): String where T : Comparable<T> {
    foo()
  }

  fun <T> load(
    identifier: T,
    refresh: Boolean
  ) where T : Comparable<T>,
          T : CharSequence {
    foo()
  }

  fun <T> describeAccountStateForUserr(
    identifier: T,
    forceRefresh: Boolean
  ): DescribedAccountState<String> where T : Comparable<T>,
                                         T : CharSequence {
    foo()
  }

  fun <T> describeAccountStateForUserr(
    identifier: T,
    forceRefresh: Boolean
  ): DescribedAccountState<String, Int>
      where T : ComparableWithAVeryLongName<T, String, Int, Long, Double, Float, Short>,
            T : CharSequence {
    foo()
  }

  fun <T> load(
    identifier: T,
    refresh: Boolean = false
  ) where T : Comparable<T>, // Ordered.
          T : CharSequence {
    foo()
  }

  fun <T> load(
    identifier: T,
    refresh: Boolean = false
  ) where T : Comparable<T>,
          /* ordered */ T : CharSequence {
    foo()
  }

  fun <T> load(
    identifier: T,
    refresh: Boolean = false
  ) where T : Comparable<T> /* ordered */,
          T : CharSequence {
    foo()
  }

  fun <T> load(
    identifier: T,
    refresh: Boolean = false
  ) where T : Comparable<T>,
          // Ordered.
          T : CharSequence,
          /* Appendable. */ T : Appendable {
    foo()
  }

  fun <T> copy(from: T, to: T) where T : Closeable, // Closed after copying.
                                     T : Flushable {
    foo()
  }

  fun <T> copy(
    from: T,
    to: T
  ) where T : Closeable,
          /* flushed */ T : Flushable {
    foo()
  }

  fun <T> copy(
    from: T,
    to: T
  ) where /* both */ T : Closeable,
                     T : Flushable {
    foo()
  }

  fun <
    TFirstVeryLongTypeParameterName,
    TSecondVeryLongTypeParameterName,
    TThirdVeryLongTypeParameter,
    TFourthTypeParameter
  > load() where TFirstVeryLongTypeParameterName : Closeable,
                 TThirdVeryLongTypeParameter : Flushable {
    foo()
  }

  fun <
    TFirstVeryLongTypeParameterName,
    TSecondVeryLongTypeParameterName,
    TThirdVeryLongTypeParameter,
    TFourthTypeParameter
  > load(id: Long) where TFirstVeryLongTypeParameterName : Closeable,
                         TThirdVeryLongTypeParameter : Flushable {
    foo()
  }

  fun <
    TFirstVeryLongTypeParameterName,
    TSecondVeryLongTypeParameterName,
    TThirdVeryLongTypeParameter,
    TFourthTypeParameter
  > load() where TFirstVeryLongTypeParameterName : Closeable {
    foo()
  }

  fun <T> @receiver:Marked(
    firstVeryLongArgumentName = 1,
    secondVeryLongArgumentName = 2,
    third = 3
  ) Heap<T>.load() where T : Closeable,
                         T : Flushable {
    foo()
  }

  @Suppress("UNCHECKED_CAST")
  fun <T> copy(from: T) where T : Closeable, T : Flushable {
    foo()
  }

  fun <T, TFirstVeryLongTypeParameterName> describe(
    identifier: T,
    forceRefresh: Boolean
  ): DescribedAccountState<String>
      where T : Any,
            TFirstVeryLongTypeParameterName : Collection<TThirdVeryLongTypeParameterNameLong> {
    foo()
  }

  fun <T, TFirstVeryLongTypeParameterName> describe(
    identifier: T,
    forceRefresh: Boolean
  ): DescribedAccountState<String> where T : Any,
                                         TFirstVeryLongTypeParameterName : Collection<TThirdLong> = load(identifier)

  fun <T, TFirstVeryLongTypeParameterName> describe(
    identifier: T,
    forceRefresh: Boolean
  ): DescribedAccountState<String>
      where T : Any,
            TFirstVeryLongTypeParameterName : Collection<TThirdLongerAndLongerAndLonger> = load(identifier)

  fun <T, TFirstVeryLongTypeParameterName> describe(
    identifier: T,
    forceRefresh: Boolean
  ): DescribedAccountState<String>
      where TFirstVeryLongTypeParameterName : Collection<TThirdVeryLongTypeParameterNameLong>,
            T : Any {
    foo()
  }

  fun <T, TFirstVeryLongTypeParameterName> describe(
    identifier: T,
    forceRefresh: Boolean
  ): DescribedAccountState<String>
      where T : Any,
            TFirstVeryLongTypeParameterName : Collection<TThirdVeryLongTypeParameterNameLong>,
            T : CharSequence {
    foo()
  }

  fun <T, TFirstVeryLongTypeParameterName> describe(
    identifier: T,
    forceRefresh: Boolean
  ): DescribedAccountState<String>
      where T : Any,
            TFirstVeryLongTypeParameterName : Collection<
              TThirdVeryLongTypeParameterNameLongerAndLongerAndLongerAndLonger
            > {
    foo()
  }

  fun <T> describe(
    identifier: T,
    forceRefresh: Boolean = false,
    timeoutMillis: Long = 1000L
  ) where T : Comparable<T>,
          T : Collection<
            TThirdVeryLongTypeParameterNameLongerAndLongerAndLongerAndLongerAndLongerAndLongerAndLonger12345678
          > {
    foo()
  }

  fun <
    TFirstVeryLongTypeParameterName,
    TSecondVeryLongTypeParameterName,
    TThirdVeryLongTypeParameter,
    TFourthTypeParameter
  > load(id: Long)
      where TFirstVeryLongTypeParameterName : Closeable,
            TThirdVeryLongTypeParameter : Comparable<TThirdVeryLongTypeParameterNameLongerAndLongerAndLonger1> {
    foo()
  }

  fun <T> copy(from: T, to: T)
      where T : Closeable, // Closed after copying.
            T : Comparable<TThirdVeryLongTypeParameterNameAndLongerAndLongerAndLongerAndLongerAndLonger> {
    foo()
  }
}

fun blocknnnnnnnnnnnnnnnnnnnnnnnnnn(id: Long, refresh: Boolean) {
  foo()
  bar()
}

fun blocknnnnnnnnnnnnnnnnnnnnnnnnnnn(
  id: Long,
  refresh: Boolean
) {
  foo()
  bar()
}

fun blocknnnnnnnnnnnnnnnnnnnnnnnnnnnn(
  id: Long,
  refresh: Boolean
) {
  foo()
  bar()
}

fun whennnnnnnnnnnnnnnn(id: Long, refresh: Boolean) = when (id) {
  1L -> a
  else -> b
}

fun whennnnnnnnnnnnnnnnn(
  id: Long,
  refresh: Boolean
) = when (id) {
  1L -> a
  else -> b
}

fun whennnnnnnnnnnnnnnnnn(
  id: Long,
  refresh: Boolean
) = when (id) {
  1L -> a
  else -> b
}

fun callnnnnnnnnnnnnnnnnn(id: Long, refresh: Boolean) = register(
  id,
  refresh,
  timeoutMillis,
  listenerForAccountStateChanges,
  anotherArgument,
  more
)

fun callnnnnnnnnnnnnnnnnnn(
  id: Long,
  refresh: Boolean
) = register(
  id,
  refresh,
  timeoutMillis,
  listenerForAccountStateChanges,
  anotherArgument,
  more
)

fun callnnnnnnnnnnnnnnnnnnn(
  id: Long,
  refresh: Boolean
) = register(
  id,
  refresh,
  timeoutMillis,
  listenerForAccountStateChanges,
  anotherArgument,
  more
)

fun lambdannnnnnnnnnnnnnnn(id: Long, refresh: Boolean) = launch {
  registry.registerAccountStateListenerForIdentifier(
    id,
    refresh,
    timeoutMillis,
    listener,
    more
  )
  done()
}

fun lambdannnnnnnnnnnnnnnnn(
  id: Long,
  refresh: Boolean
) = launch {
  registry.registerAccountStateListenerForIdentifier(
    id,
    refresh,
    timeoutMillis,
    listener,
    more
  )
  done()
}

fun lambdannnnnnnnnnnnnnnnnn(
  id: Long,
  refresh: Boolean
) = launch {
  registry.registerAccountStateListenerForIdentifier(
    id,
    refresh,
    timeoutMillis,
    listener,
    more
  )
  done()
}
