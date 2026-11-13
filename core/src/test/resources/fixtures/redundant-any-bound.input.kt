class Inline<T : Any?>

interface Qualified<T : kotlin.Any?, U>

typealias Alias<T : Any?> = List<T>

fun <T : Any?> function(value: T) {}

val <T : Any?> T.property: Int get() = 1

class Variance<out T : Any?, in U : Any?>

inline fun <reified T : Any?> reified() {}

fun <T : (Any?)> parenthesized() {}

fun <T> whereOnly() where T : Any? {}

fun <T> expressionBody(): Int where T : Any? = 1

class WhereAll<T, U> where T : Any?, U : kotlin.Any? {
  fun f() {}
}

class WhereFirst<T, U> where T : Any?, U : Comparable<U>

class WhereLast<T, U>(val t: T) where U : Comparable<U>, T : Any? {
  fun f() {}
}

fun <T, U> whereMiddle() where T : Comparable<T>, U : Any?, T : CharSequence {}

class Outer {
  class Bodiless<T> where T : Any?

  fun member() {}
}

class Last<T> where T : Any?

fun <T : Any?> inlineAndWhere() where T : Comparable<T> {}

fun <T> twoInWhere() where T : Any?, T : Comparable<T> {}

fun <T : @Annotated Any?> annotated() {}

fun <T : /* why */ Any?> commentInline() {}

fun <T> commentInWhere() where T : /* why */ Any? {}

fun <T> commentAfterWhere() where /* why */ T : Any? {}

class NonNull<T : Any>

class Other<T : Comparable<T>?>

class SecondaryConstructor {
  class Bodiless<T> where T : Any?
  constructor(x: Int)
}
