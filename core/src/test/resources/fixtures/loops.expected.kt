class Examples {
  fun forLoops(items: List<Item>, map: Map<String, Int>) {
    for (item in items) {
      handle(item)
    }
    for (item in items) {
      handle(item)
    }
    for (item: Item in items) {
      handle(item)
    }
    for ((key, value) in map) {
      put(key, value)
    }
    for ((key, value) in map) {
      if (value == 0) continue else break
    }
    for ((key, _) in map) {
      remove(key)
    }
    for (i in 0 until size) {
      array[i] = other[i]
    }
    for (x in numbers) {
      if (x % prime != 0) send(x)
    }
    for (x in rows) {
      for (y in columns) {
        draw(x, y)
      }
    }
    for (x in rows) {
      for (y in columns) {
        draw(x, y)
      }
    }
    for (item in items) {}
    for (item in items) {}
    for ((label, case) in mapOf(
      "running the query" to (IllegalStateException("cannot run the query") to null),
      "mapping a row" to (IllegalArgumentException("cannot map row") to mock<SQLiteStatement>())
    )) {
      run(label, case)
    }
    for (
      dependentName in dependentsByReferencedName[pendingReferences.removeFirst()]
        .orEmpty()
        .filterNot { it in seen }
        .map { it.name }
    ) {
      check(dependentName)
    }
    for (t in trace) {
      println("\tat ${t.className}.${t.methodName}(${t.fileName}:${t.lineNumber})\tat ${t.className}.${t.methodName}")
    }
  }

  fun whileLoops() {
    while (true) {
      send(Unit)
    }
    while (true) {
      send(Unit)
    }
    while (index < sql.length && sql[index].isDigit()) {
      index++
    }
    while (bufferEndCounter <= globalIndex) {}
    while (
      usedNames.any { it.normalizedSqlIdentifier() == temporaryName.normalizedSqlIdentifier() } &&
      attemptsSoFar < maximumAttempts
    ) {
      next()
    }
    while (x);
    for (item in items);
    after()
  }

  fun doWhileLoops() {
    do {
      step()
    } while (running)
    do {
      step()
    } while (running)
    do {
      step()

      check()
    } while (
      running &&
      attemptsSoFar < maximumAttempts &&
      dependentsByReferencedName.isNotEmpty() &&
      ready()
    )
  }

  fun labels() {
    retry@ while (true) {
      break@retry
    }
    process_cell@ for (i in 0 until SEGMENT_SIZE) {
      continue@process_cell
    }
    outer@ do {
      step()
    } while (running)
  }

  fun comments() {
    while (cur.isRemoved) {
      cur = cur.prevNode // rollback to prev non-removed (or list head)
    }
    while (true) {
      send(Unit) // no allocations
    }
    for (item in items) { // Items in order.
      handle(item)
    }
    for (item in items) {
      handle(item)
    } // Every item is handled.
    while (processNextEvent() <= 0) {
      /* spin */
    }
    while (select(builder)) {
      /* do nothing */
    }
    while (ready()) {
      /* first */
      step()
    }
    while (ready()) {
      /* first */
      step()
    }
    while (ready()) {
      // Nothing to do.
    }
    for (cont in cur)
      // Resumes each one.
      cont.resume(Unit)
    for (cont in cur) // Resumes each one.
      cont.resume(Unit)
  }

  fun nested(items: List<Item>) = items.map { item ->
    for (part in item.parts) {
      add(part)
    }
  }

  fun blockCommentBodies() {
    /* Nothing yet. */
  }

  fun blockCommentLambdas() {
    callback {
      /* Nothing yet. */
    }
    callback { item ->
      /* Nothing yet. */
    }
    callback {
      /* Nothing yet. */
    }
    callback {
      /* First. */
      step()
    }
    callback { item ->
      /* First. */
      step(item)
    }
  }

  fun whenEntries(event: Event): Any {
    when (event) {
      is Start -> for (item in items) {
        handle(item)
      }
      is Stop -> while (true) {
        wait()
      }
    }
    return when (event) {
      is Start -> {
        for (item in items) {
          handle(item)
        }
      }
      else -> {
        do {
          step()
        } while (running)
      }
    }
  }

  fun emptyBody() {
    while (depth.get() > 0);
    check(depth.get() == 0)
  }
}
