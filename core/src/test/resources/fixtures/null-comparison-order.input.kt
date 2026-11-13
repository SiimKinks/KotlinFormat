package fixtures

fun equality(name: String?, other: Any?) {
  if (null == name) return
  if (null != name) return
  if (null === other) return
  if (null !== other) return
}

fun operands(name: String?, items: List<String>?): Boolean {
  val call = null == items?.firstOrNull()
  val receiver = null == this
  val literal = null != "text"
  val select = null == when (name) {
    null -> null
    else -> name
  }
  return null == name && null != items
}

fun leftAlone(name: String?, a: Int, b: Int, c: Int, d: Int, flag: Boolean) {
  val both = null == null
  val branch = null == if (flag) name else null
  f(a < b, null == c > (d))
  val commented = null == /* name */ name
  val ordered = name == null
  val prefix = null == -a
  val parenthesized = null == (name)
}
