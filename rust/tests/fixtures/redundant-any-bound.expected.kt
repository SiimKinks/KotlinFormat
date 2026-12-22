class Inline<T>

interface Qualified<T, U>

typealias Alias<T> = List<T>

fun <T> function(value: T) {}

val <T> T.property: Int get() = 1

class Variance<out T, in U>

inline fun <reified T> reified() {}

fun <T> parenthesized() {}

fun <T> whereOnly() {}

fun <T> expressionBody(): Int = 1

class WhereAll<T, U> {
  fun f() {}
}

class WhereFirst<T, U> where U : Comparable<U>

class WhereLast<T, U>(val t: T) where U : Comparable<U> {
  fun f() {}
}

fun <T, U> whereMiddle() where T : Comparable<T>, T : CharSequence {}

class Outer {
  class Bodiless<T>

  fun member() {}
}

class Last<T>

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
