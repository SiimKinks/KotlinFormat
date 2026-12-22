package fixtures

fun equality(name: String?, other: Any?) {
  if (name == null) return
  if (name != null) return
  if (other === null) return
  if (other !== null) return
}

fun operands(name: String?, items: List<String>?): Boolean {
  val call = items?.firstOrNull() == null
  val receiver = this == null
  val literal = "text" != null
  val select = when (name) {
    null -> null
    else -> name
  } == null
  return name == null && items != null
}

fun leftAlone(
  name: String?,
  a: Int,
  b: Int,
  c: Int,
  d: Int,
  flag: Boolean
) {
  val both = null == null
  val branch = null == if (flag) name else null
  f(a < b, null == c > (d))
  val commented = null == /* name */ name
  val ordered = name == null
  val prefix = null == -a
  val parenthesized = null == (name)
}
