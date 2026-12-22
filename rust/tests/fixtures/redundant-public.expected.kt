package fixtures

typealias Name = String

const val VERSION = 3

val retries = 3

fun top() = "top"

annotation class Marker(val value: String = "")

fun interface Action {
  fun run(): Int
}

interface Shape {
  val area: Double

  fun describe() = "shape"

  companion object {
    const val UNIT = "cm"
  }
}

abstract class Base(val id: Int) {
  abstract fun kind(): String

  open fun open() = 1

  public override fun toString(): String = kind()
}

open class Square @Inject constructor(
  val side: Double,
  var label: Name
) : Base(1),
    Shape {
  constructor(side: Double) : this(side, "square")

  public override val area: Double get() = side * side

  override fun kind() = "square"

  var counter = 0

  var doubled = 0
    set(value) {
      field = value * 2
    }

  val computed: Int get() = counter + 1
  lateinit var late: String

  val inlined
    inline get() = 42

  var guarded = 0
    @Inject
    set

  var hidden = 0
    private set

  inner class Inner {
    fun outer(): Double = side
  }

  object Registry {
    val names = listOf("a")
  }
}

class Plain

class Explicit(x: Int)

data class Point(
  val x: Int,
  val y: Int
)

enum class Color(val rgb: Int) {
  RED(1),
  GREEN(2);

  fun hex() = "#$rgb"
}

enum class Kept public constructor(val code: Int) {
  ONE(1)
}

sealed class Result public constructor() {
  class Success(val value: Int) : Result()
}

open class Parent {
  protected open val secret = 1

  protected open fun widened() = 1
}

class Child : Parent() {
  public override val secret = 2

  public override fun widened() = 2

  override var label = ""
    public set
}

interface Bodyless {
  val value: Int
  var mutable: Int
}

object Constants {
  const val LIMIT = 1
    public get

  @JvmField
  val exposed = 1
    public get
}

val String.extension: Int

val delegated: Int by lazy { 1 }

public internal fun conflicting() = 1

fun local() {
  public fun nested() = 1

  public val value = 2
}

/* about the function */
fun commented() {}

// about the line
fun lineCommented() {}

@Suppress("unused")
/* inline */
inline fun annotated() {}

/** Documented. */
// about the class
class Documented

context(scope: Scope)
/* scoped */
fun scoped() {}

class CommentedConstructor /* why */ constructor(x: Int)

class LineCommentedConstructor public // why
constructor(x: Int)

class CommentedParameters(
  /* first */ val x: Int,
  // second
  val y: Int
)

class CommentedAccessors {
  var y = 1
    /* kept accessor */
    get

  var z = 1
    // with a body
    set(value) {
      field = value + 1
    }
}
