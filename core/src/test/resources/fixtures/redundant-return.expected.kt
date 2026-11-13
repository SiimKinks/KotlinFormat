package fixtures

fun finish() {
  work()
}

fun only() {}

fun terminated() {
  work()
}

class Counter {
  var count = 0
    set(value) {
      field = value.coerceAtLeast(0)
    }

  constructor(start: Int) {
    count = start
  }
}

val anonymous = fun() {
  work()
}

fun outer() {
  fun inner() {
    work()
  }
  inner()
}

fun commentBefore() {
  work()
  // done
  return
}

fun commentAfter() {
  work()
  return // done
}

fun eachItem(items: List<String>) {
  items.forEach {
    if (it.isEmpty()) return@forEach
    println(it)
    return@forEach
  }
}

fun lambdaReturn() {
  run {
    work()
    return
  }
}

fun conditional(ready: Boolean) {
  work()
  if (ready) {
    work()
    return
  }
}

fun branches(event: Event) {
  when (event) {
    is Start -> work()
    else -> return
  }
}

fun guarded() {
  try {
    work()
    return
  } finally {
    cleanup()
  }
}

fun name() {
  work()
  return@name
}

fun value(): Int {
  work()
  return 1
}
