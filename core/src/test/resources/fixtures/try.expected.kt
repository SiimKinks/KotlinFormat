class Examples {
  fun statements() {
    try {
      block.run()
    } finally {
      unTrackTask()
    }
    try {
      withTimeout(timeLimit) {
        senders.forEach { it.join() }
      }
    } catch (e: CancellationException) {
      println("!!! Test timed out $e")
    } catch (_: IllegalStateException) {
      reset()

      retry()
    } finally {
      progressJob.cancel()
    }
    try {
      login()
    } catch (e: NoMatchingRootException) {}
    try {} finally {}
  }

  fun values(): String? {
    val immediate = try {
      main.immediate
    } catch (e: UnsupportedOperationException) {
      null
    }
    return try {
      load(immediate)
    } catch (e: IOException) {
      null
    }
  }

  fun comments() {
    try { // Starts the worker.
      start()
    } catch (_: ClassNotFoundException) { // Do not fail if the factory is not found
      recover()
    } finally { // paranoia
      eventLoop?.decrementUseCount()
    }
    try {
      start()
    } catch (_: IOException) {
      // Already closed.
    }
    try {
      start()
    }
    // Only a failed start is expected here.
    catch (_: IOException) {
      recover()
    }
  }

  internal fun AutoCloseable.close(quietly: Boolean) = when {
    quietly -> try {
      close()
    } catch (_: Exception) {}
    else -> close()
  }

  suspend fun receive(): Any = try {
    channel.receive()
  } catch (e: ClosedReceiveChannelException) {
    CLOSED
  }

  internal actual fun systemProp(
    propertyName: String
  ): String? = try {
    System.getProperty(propertyName)
  } catch (e: SecurityException) {
    null
  }

  private fun ScheduledExecutorService.scheduleBlock(
    block: Runnable,
    timeMillis: Long
  ): ScheduledFuture<*>? = try {
    schedule(block, timeMillis, TimeUnit.MILLISECONDS)
  } catch (e: RejectedExecutionException) {
    null
  }

  fun inLambdas(items: List<String>) = items.map { item ->
    try {
      item.toInt()
    } catch (_: NumberFormatException) {
      0
    }
  }
}
