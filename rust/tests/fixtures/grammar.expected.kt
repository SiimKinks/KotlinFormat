package grammar

fun blockCommentOverLines(first: Int, second: Int): Int = first /* one
        two */ + second

val lambdaComment = items.map { // names the items
    item -> item.name }

val literal =
    // explains the object
    object : Runnable {
      override fun run() {}
    }

val commentedFunction = register(
  "click",
  // handles the click
  fun(event: Event) {
    handle(event)
  }
)

val leadingFunction = register(
  1,
  /* c */ fun() {
    act()
  },
  2
)

val localAfterComment = run {
  // explains the function
  fun local() {}
  local()
}

val annotated: @Composable (() -> Unit)? = null
val safeReceiver: String?.() -> Unit = {}
val withContext: suspend context(Scope) Receiver.() -> Unit = {}

fun (T & Any).intersection() = this

fun (Receiver.() -> Unit).functionReceiver() {}

val (() -> Unit).size get() = 1

fun <T> List<T?.() -> Unit>.runAll(x: T) {}

fun @Handler({ fun Scope?.nested() {} }) Receiver.annotated() {}

class Accessors {
  var x = 1
    private set

  var w: Int = 1
    @VisibleForTesting
    internal set

  val y: Int get() = x
  val z = 2

  val shared: List<Int>
    field: MutableList<Int>

  companion {
    fun create() = Accessors()
  }
}

enum class Words {
  inner,
  open;

  fun f() = 1
}

fun statements(a: Boolean, b: Any) {
  inner@ for (i in 1 .. 2) {
    continue@inner
  }
  for (@Suppress("unused") i in 1 .. 2) {}
  val f = if (a) { x: Int -> x } else { x: Int -> -x }
  val g = when (b) {
    is Int -> { p: Int, q: Int -> p + q }
    else -> { _: Int, _: Int -> 0 }
  }
  context("dsl") {
    build()
  }
  (val name, val years: Int = age) = b
  [val left, val right] = b
  val local = 1
  use(local)
  val text = b as String
  if (a) else use(b)
  print("${b ?: return}")
  run {
    /** documents nothing */
    use(b)
  }
}
