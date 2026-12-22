fun expressionBodies() {
  fun one(): Int {
    return first()
  }
  {
    second()
  }
  fun two(): Int {
    return first()
  }
  label@{
    second()
  }
  fun three(): Int {
    return first()
  }
  @Suppress("unused")
  {
    second()
  }()
  fun four(): Int = first();
  {
    second()
  }
  first();
  label@{ second() }.invoke()
}

fun elseBraces(a: Boolean, b: Boolean, c: Boolean) {
  if (a) {
    first()
  } else {
    if (b) second()
  }
  {
    third()
  }
  if (a) {
    first()
  } else {
    if (b) {
      second()
    } else {
      if (c) third()
    }
  }
  {
    fourth()
  }
  if (a) first() else if (b) second();
  {
    third()
  }
}

fun classBodies() {
  class One {}
  { val x = 1 }
  class Two : Base() {}
  { val x = 1 }
}

fun whenBraces(a: Boolean) {
  when {
    a -> {
      first()
    }
    { true }() -> second()
    else -> third()
  }
}
