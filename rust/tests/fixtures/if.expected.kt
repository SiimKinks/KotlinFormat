class Examples {
  fun blocks(newIndex: Int) {
    if (newIndex == 0) {
      parkedWorkersStackNextIndex(worker)
    } else if (newIndex < 0) {
      reset()
    } else {
      newIndex
    }
    if (ready) {
      start()
    }
  }

  fun guards(iterator: Iterator<Int>): Int? {
    if (!iterator.hasNext()) return null
    if (value == 1) expect(2) else expect(4)
    if (!entered) {
      throw UncaughtExceptionsBeforeTest().apply {
        addSuppressed(throwable)
      }
    }
    if (it.active) {
      loggedInFlow.onNext(route.content)
    } else {
      route.toLogin(loggedInFlow, sessionRepository, analytics, navigator)
    }
    if (state is CompletedExceptionally) {
      onCancelled(state.cause, state.handled)
    } else if (state is Cancelled) {
      onCancelledState(state)
    } else {
      onCompleted(state as T)
    }
    return iterator.next()
  }

  fun conditions() {
    if (
      entering
        .presenters()
        .any { !it.isBound() }
    ) {
      attach(entering)
    }
    if (
      keepFailing.get() &&
      ThreadLocalRandom
        .current()
        .nextBoolean()
    ) {
      throw TestException()
    }
    if (
      !token.quotedIdentifier &&
      token.word == "references" &&
      tokens
        .getOrNull(index + 2)
        ?.isPunctuation("(") == true
    ) {
      skip(index)
    }
    if (assertReturnTypeSameAsFirstParamType(
      firstMethod = objectToDbValueMethod,
      secondMethod = dbValueToObjectMethod
    )) {
      return
    }
  }

  fun values(): Flow<Long> {
    val sharedFlow = if (usingStateFlow) {
      upstream.stateIn(sharingScope, started, 0L)
    } else {
      upstream.shareIn(sharingScope, started, replay)
    }
    val short = if (enabled) 1 else 0
    return if (
      combined !== Dispatchers.Default &&
      combined[ContinuationInterceptor] == null
    ) {
      debug + Dispatchers.Default
    } else {
      debug
    }
  }

  internal fun <T> recoverResult(
    state: Any?,
    uCont: Continuation<T>
  ): Result<T> = if (state is CompletedExceptionally) {
    Result.failure(recoverStackTrace(state.cause, uCont))
  } else {
    Result.success(state as T)
  }

  public suspend fun <T> awaitAll(
    vararg deferreds: Deferred<T>
  ): List<T> = if (deferreds.isEmpty()) {
    emptyList()
  } else {
    AwaitAll(deferreds)
      .await()
  }

  fun sign(value: Int) = if (value < 0) -1 else 1
}
