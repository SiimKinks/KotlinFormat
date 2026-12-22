package fixtures

class Plain()

class Keyword constructor()

class WithSupertypes() : Base(), Other

class LongSupertypes() : FirstVeryLongInterfaceName, SecondVeryLongInterfaceName, ThirdVeryLongInterfaceName, FourthInterfaceName

class Constrained<T>() where T : Any

class EmptyBody() {}

enum class Direction() {
  NORTH(),
  SOUTH
}

annotation class Marker()

sealed class Result()

abstract class Shape()

private class Hidden()

actual class Platform()

internal actual annotation class BenignDataRace()

external class Element()

actual class ActualOuter {
  actual class Member()

  class Helper()
}

external object Module {
  class Component()
}

class Outer() {
  inner class Inner()

  class Nested()
  val size = 1
}

fun local() {
  class Local()
  println(Local())
}

class Injected @Inject constructor()

class Private private constructor()

data class Data()

class WithSecondary() {
  constructor(value: Int) : this()
}

expect class Expected()

expect class ExpectedOuter {
  class Inside()
}

interface Contract()

class CommentInside(/* none */)

class CommentBefore /* none */ ()

class Host {
  class BeforeConstructor()
  constructor(value: Int)
}

class AnnotatedHost {
  class BeforeConstructor()
  @Inject constructor(value: Int)
}

class PrivateHost {
  class BeforeConstructor()
  private constructor(value: Int)
}

fun parenthesized() {
  class Local()
  (1 + 2).let(::println)
}

fun softKeyword() {
  class Local()
  value(1)
}

fun constructorCall() {
  class Local()
  constructor()
}

object Singleton : Base()

val anonymous = object : Base() {}
