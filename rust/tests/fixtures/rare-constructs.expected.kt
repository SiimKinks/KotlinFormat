@file:Suppress("x")

package a.b

/** Doc [x] @param p text */
context(ctx: Ctx, _: Other)
fun <T : Any> f(p: T): Int where T : Comparable<T> {
  contract {
    returns() implies (p != null)
  }
  return 1
}

context(Ctx)
fun g() = Unit

@JvmInline
value class V(val x: Int)

typealias F<T> = (T) -> Unit

enum class E(val n: Int) {
  A(1) {
    override fun h() = 2
  },
  B(3);

  open fun h() = 0
}

class K<in T, out R : Any>(@param:Ann val x: Int) : I by impl, J(), L {
  constructor(y: String) : this(1)

  init {}

  companion object Named
}

val dyn: dynamic = 1

fun d() {
  val (a1, a2) = pair
}

val s = $$"price: $$x and $$y"
val l = { x: Int -> x }
val ref = String::length
val cls = List::class
val inter: (A & B)? = null

val m = when (x) {
  is A if x.ok -> 1
  else -> 2
}

val arr = [1, 2]

fun Int.ext(vararg q: suspend Int.() -> Unit): Nothing = TODO()

object O : Base() {
  val p: Int get() = field
}

val explicit: List<Int>
  field = mutableListOf()

abstract class Ab {
  abstract val v: Int

  protected abstract fun w()
}

annotation class Ann(val k: Array<String> = [])

interface I {
  fun i()
}

fun interface Fi {
  fun run()
}

expect class Ex

actual typealias Ac = Int
