package fixtures

fun types(value: Any) {
  if (!(value is String)) return
  if (!(value !is Number)) return
}

fun membership(item: Int, items: List<Int>) {
  if (!(item in items)) return
  if (!(item !in items)) return
}

fun equality(a: Any, b: Any) {
  if (!(a == b)) return
  if (!(a != b)) return
  if (!(a === b)) return
  if (!(a !== b)) return
}

fun positions(a: Int, b: Int, items: List<Int>, flag: Boolean): Boolean {
  val missing = !(a in items)
  var changed = false
  changed = !(a == b)
  while (!(a in items)) {
    break
  }
  if (flag && !(a == b) || !(b in items)) return true
  check(!(a == b))
  val label = "${!(a == b)}"
  val kind = when {
    !(a == b) -> "different"
    else -> !(b in items)
  }
  return !(a == b)
}

fun differs(a: Int, b: Int) = !(a == b)

fun spread(
  first: String,
  second: String
): Boolean = !(first ==
  second)

fun leftAlone(a: Int, b: Int, c: Int, d: Int, e: Int, flag: Boolean, value: Any) {
  val operand = !(a == b) == flag
  val openRight = !(a == if (flag) d else a) && flag
  f(!(a == b < c), d > (e))
  val commented = !(a == /* same */ b)
  val ordering = !(a < b)
  val logical = !(flag && flag)
  when (flag) {
    !(value is String) -> Unit
    else -> Unit
  }
  when {
    !(value is (Int)) -> Unit
    !(value is () -> Unit) -> Unit
    !(value is suspend () -> Unit) -> Unit
    !(value is Map<String, () -> Unit>) -> Unit
  }
}
