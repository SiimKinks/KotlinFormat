fun calls() {
  val cases = mapOf(
    "invalid" to "indent = 2\nindent = none\n",
    "other version" to "version = 0.0.1\n"
  )
  nodes[nextIndex] = setLinkToPrevious(nodes[nextIndex], previousIndex)
  Files.move(
    from.toPath(),
    to.toPath(),
    StandardCopyOption.ATOMIC_MOVE,
    StandardCopyOption.REPLACE_EXISTING
  )
  launch(
    dispatcher + CoroutineName(coroutineName),
    CoroutineStart.ATOMIC
  ) {
    work()
  }
  assertThat(rows).isEqualTo(
    listOf(
      Row(1L, 1L),
      Row(2L, 2L),
      Row(3L, 3L),
      Row(4L, null),
      Row(5L, 5L)
    )
  )
  val next = if (valid) {
    repository.saveSessionForUser(
      input.userName,
      input.password,
      input.rememberMe
    )
  } else {
    invalid
  }
  val single = wrap(
    listOf(
      firstElementOfTheList,
      secondElementOfTheList,
      thirdElementOfTheList
    )
  )
  Arguments.of(
    "default on a count stream",
    "count.runQueryOrDefault(0L)",
    "receiver type mismatch"
  )
  when (mode) {
    TickerMode.FIXED_PERIOD -> fixedPeriodTicker(delayMillis, initialDelayMillis, channel)
    TickerMode.FIXED_DELAY -> fixedDelayTickerWithAVeryLongName(
      delayMillis,
      initialDelayMillis,
      channel
    )
  }
}

fun nestedCalls() {
  assertThat(
    listOf(
      result,
      file.readText(),
      formatted.readText()
    )
  )
  .isEqualTo(expected)
  assertThat(
    run("--cache-dir", cacheDirectory.path, "--check", root.path)
  )
  .isEqualTo(expected)
  val finder = StrongComponentsFinder(
    listOf(third, first, second, fourth, fifth, self)
  )
  check(
    results == listOf(1L, 2L, 3L) ||
        results == listOf(1L, 2L, 3L, 4L, 5L, 6L)
  )
  check(queue.addLast(Item(producer, index++)))
  assertThat(result.out)
    .isEqualTo("${File(root, "linked/A.kt").path}\n${file.path}\n")
}

class Signatures {
  override fun dispatch(
    context: CoroutineContext,
    block: Runnable
  ) = dispatcher.dispatch(context, block)

  override fun dispatch(context: Context, block: Runnable) = dispatcher.dispatch(context, block)

  public fun <T> Flow<T>.onErrorResumeNext(
    fallback: Flow<T>
  ): Flow<T> = noImpl()

  public fun <T> Flow<T>.onErrorRetry(fallback: Flow<T>): Flow<T> = noImpl()

  fun isReady(connection: Connection, schema: Schema): Boolean = connection.isOpen && schema.isCurrent
}
