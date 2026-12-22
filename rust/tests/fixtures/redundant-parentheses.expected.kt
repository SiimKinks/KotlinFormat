package fixtures

annotation class Tag(val value: Int)

@Tag(1)
class Positions(val size: Int = 2 * 8) : Base(size) {
  val total = size + 1
  val cache by lazy { size * 2 }
  val label: String get() = "s$size"

  fun area(width: Int) = width * size

  fun statements(items: List<Int>, i: Int): Int {
    val (head, tail) = items.first() to items.last()
    var sum = 0
    sum += items[i]
    sum = sum * 2
    log(message = sum, *items.toTypedArray())
    if (sum > 0) println("${sum + 1}")
    while (sum > 100) {
      sum /= 2
    }
    do {
      sum--
    } while (sum > 50)
    for (item in items) {
      println(item)
    }
    when (sum) {
      0 -> println("zero")
      in 1 .. 9 -> println("digit")
      else -> println("many")
    }
    when {
      sum > 99 || sum < 0 -> println("wide")
    }
    val sign = if (sum > 0) 1 else if (sum < 0) -1 else 0
    if (sign > 0) println(sign) else println(-sign)
    println(sign)
    if (sum < 0) throw IllegalStateException("negative")
    return sum + head + tail
  }
}

fun words(x: Int): Int {
  val y = if (x > 0) x else -x
  if (y < 0) throw IllegalStateException()
  return y
}

fun lineBreaks(
  first: Int?,
  second: Int,
  total: Int,
  extra: Int
) {
  val sum = total + extra
  val either = first ?: second
  log(first ?: second)
}

fun doubles(
  size: Int,
  callback: () -> Unit
) {
  val triple = size
  val text = (size).toString()
  val sum = (size) + 1
  (callback)()
  log((size) * 2)
}

fun untouched(
  a: Int,
  b: Int,
  text: String?,
  items: List<Int>,
  value: Any,
  callback: () -> Unit
) {
  val operand = (a + b) * 2
  val prefix = -(a + b)
  val receiver = (a + b).toString()
  (callback)()
  val isCheck = (value) is String
  val asCast = (value) as String
  val inCheck = (a) in items
  val elvis = (text) ?: "none"
}

fun skipped(
  a: Int,
  b: Int,
  c: Int,
  d: Int,
  flag: Boolean,
  x: Any?
) {
  check((a < b), c > (d))
  when (x) {
    (a < b),
    c > (d) -> log(a)
  }
  if (flag) (if (a > b) log(a)) else log(b)
  (if (flag) log(a))
  (when (a) {
    1 -> log(a)
  })
  val count = run {
    (if (flag) 1)
  }
  val built = (build())
  {
    log(built)
  }
  (try {
    log(a)
  } catch (e: Exception) {
    log(b)
  })
  catch(e) {
    log(c)
  }
  ({
    log(a)
  })
  if (flag) {
    ({
      log(a)
    })
  } else {
    ({
      log(b)
    })
  }
  (@Suppress("UNCHECKED_CAST") x as List<String>)
  (label@ log(a))
  (fun named() {})
  (fun() {}.invoke())
  var total = 0
  (total = 1)
  log((total = 2))
  log(( /* first */ a))
  log((a + /* sum */ b))
  (log(a) // why
    )
  when {
    (x is (Int)) -> log(a)
    (x is (() -> Unit)) -> log(b)
  }
}

fun typeChecks(x: Any?) {
  when {
    (x is () -> Unit) -> log(x)
    (x !is suspend Int.(String) -> Unit) -> log(x)
    (x is (() -> Unit)?) -> log(x)
    (x is Map<String, () -> Unit>) -> log(x)
    x as? Int != null -> log(x)
    x is Map<String, Int> -> log(x)
  }
}

fun softKeywords() {
  val delegated: Int
  (by(lazy { 1 }))
  val read: Int
  (get())
  (data)
  class Holder
  run { value }
}
