package fixtures

fun chain(a: Boolean, b: Boolean, c: Boolean) {
  if (a) {
    first()
  } else if (b) {
    second()
  } else {
    third()
  }
  if (a) {
    first()
  } else if (b) {
    second()
  } else if (c) {
    third()
  } else {
    fourth()
  }
}

fun value(a: Boolean, b: Boolean): Int {
  val number = if (a) 1 else if (b) 2 else 3
  return if (a) number else if (b) 4 else 5
}

fun selected(a: Boolean, b: Boolean) = if (a) "a" else if (b) "b" else "c"

fun mapped(
  a: Boolean,
  b: Boolean,
  items: List<Int>
) = items.map {
  if (a) 1 else if (b) 2 else 3
}

fun nonExhaustive(a: Boolean, b: Boolean, items: List<Int>) {
  if (a) first() else if (b) second()
  for (item in items) {
    if (a) first() else if (b) second()
  }
  items.forEach {
    if (a) first() else if (b) second()
    third()
  }
  when {
    a -> if (b) first() else if (a) second()
    else -> third()
  }
}

fun leftAlone(
  a: Boolean,
  b: Boolean,
  c: Boolean,
  items: List<Int>
) {
  if (a) {
    first()
  } else {
    // only when b
    if (b) second()
  }
  if (a) {
    first()
  } else {
    if (b) second()
    third()
  }
  val sum = 1 +
      if (a) {
        1
      } else {
        if (b) 2 else 3
      }
  if (c) {
    if (a) {
      first()
    } else {
      if (b) second()
    }
  } else {
    third()
  }
  items.forEach {
    if (a) {
      first()
    } else {
      if (b) second()
    }
  }
  val result = run {
    if (a) {
      1
    } else {
      if (b) 2
    }
  }
}
