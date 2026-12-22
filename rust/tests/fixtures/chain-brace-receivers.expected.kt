fun lambdaReceiver() {
  val doubled = flow {
    emit(1)
    emit(2)
  }
  .map { it * 2 }
  .toList()
  launch(Dispatchers.IO) {
    refresh()
    notifyListeners()
  }
  .join()
  val connection = openConnection(
    url = endpoint,
    timeoutMillis = 5_000
  ) {
    configure(it)
    it.connect()
  }
  .also {
    log(it)
  }
  .getOrThrow()
  val total = run outer@{
    if (empty) return@outer 0
    compute()
  }
  .plus(offset)
  .toString()
  val committed = transaction { connection ->
    connection.execute(statement)
    connection.commit()
  }
  .also {
    log(it)
  }
  .getOrThrow()
}

fun elvisAfterBrace() {
  val cached = synchronized(lock) {
    refreshIfStale()
    cache[key]
  }
  ?: return
  val parsed = runCatching {
    load()
    parse()
  }
  .getOrNull()
  ?: defaultValue
}

fun unchanged() {
  val value = run { width * height }
    .toString()
    .trim()
  val thread = Thread {
    work()
  }
  .also {
    register(it)
  }
  val handler = object : Runnable {
    override fun run() {
      work()
    }
  }
  .also {
    register(it)
  }
}

fun otherReceivers() {
  val runnable = object : Runnable {
    override fun run() {
      work()
    }
  }
  .also {
    register(it)
  }
  .run()
  val label = when (state) {
    State.Idle -> "idle"
    else -> "busy"
  }
  .uppercase()
  .trim()
  val result = try {
    compute()
  } catch (e: IOException) {
    null
  } finally {
    close()
  }
  .toString()
  .trim()
  val parsed = try {
    parse(input)
  } catch (e: ParseException) {
    null
  }
  ?.value
  ?: fallback
  val name = when (kind) {
    Kind.User -> user.name
    else -> group.name
  }
  ?: "unknown"
  val sorted = if (closed) {
    emptyList()
  } else {
    closed = true
    pending.toList()
  }
  .sorted()
  .distinct()
  val publisher = {
    error(42)
  }
  .asFlow()
  .asPublisher()
  val annotated = build @Suppress("UNCHECKED_CAST") {
    add(item as T)
    add(other as T)
  }
  .toList()
  .sorted()
}

fun comments() {
  val items = buildList {
    add(first)
    add(second)
  } // the defaults
  .filter { it.enabled }
  .sorted()
  val names = buildList {
    add(first)
    add(second)
  }
  // only the enabled ones
  .filter { it.enabled }
  .map { it.name }
}

fun nested() {
  val outer = coroutineScope {
    val inner = async {
      load()
      parse()
    }
    .await()
    .trim()
    inner.length
  }
  .plus(1)
  .toString()
}

fun suffixedReceivers() {
  val asserted = flow {
    emit(1)
    emit(2)
  }!!
  .map { it + 1 }
  .toList()
  val twice = flow {
    emit(1)
    emit(2)
  }!!!!
  .map { it + 1 }
  .toList()
  val indexed = flow {
    emit(1)
    emit(2)
  }[0]
  .map { it + 1 }
  .toList()
  val wrapped = (flow {
    emit(1)
    emit(2)
  })
  .map { it + 1 }
  .toList()
  val cached = synchronized(lock) {
    refreshIfStale()
    caches
  }[key]
  ?: return
  val kept = flow {
    emit(1)
    emit(2)
  }!!
  .also {
    log(it)
  }
  val short = items[0]!!
    .map { it + 1 }
    .toList()
  val brokenIndex = matrix {
    fill(0)
  }[
    someVeryLongRowIndexExpressionName,
    anotherVeryLongColumnIndexExpressionName,
    yetAnotherLongIndexExpressionName,
    last
  ]
    .map { it + 1 }
    .toList()
}
