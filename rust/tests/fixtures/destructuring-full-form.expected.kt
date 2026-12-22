fun destructuring() {
  (val doubled = value) = Box(21)
  (val a, var b: Int) = pair
  val (c = first, d = second) = pair
  val [e, f] = pair
  var [g, h: Int] = pair
  for ((val key = first, val value) in map) {}
  for ([i, j] in pairs) {}
  map.forEach { (val name = key) -> name }
  pairs.forEach { [x, y] -> x }
}
