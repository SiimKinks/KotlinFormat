package fixtures

public typealias Name = String

public const val VERSION: Int = 3

public val retries: Int = 3

public fun top(): String = "top"

public annotation class Marker(public val value: String = "")

public fun interface Action {
  public fun run(): Int
}

public interface Shape {
  public val area: Double
  public fun describe(): String = "shape"

  public companion object {
    public const val UNIT: String = "cm"
  }
}

public abstract class Base public constructor(public val id: Int) {
  public abstract fun kind(): String
  public open fun open(): Int = 1
  public override fun toString(): String = kind()
}

public open class Square @Inject public constructor(public val side: Double, public var label: Name) : Base(1), Shape {
  public constructor(side: Double) : this(side, "square")

  public override val area: Double get() = side * side
  override fun kind(): String = "square"

  public var counter: Int = 0
    public set
  public var doubled: Int = 0
    public set(value) {
      field = value * 2
    }
  public val computed: Int
    public get() = counter + 1
  public lateinit var late: String
    public set
  public val inlined: Int
    public inline get() = 42
  public var guarded: Int = 0
    @Inject public set
  public var hidden: Int = 0
    private set

  public inner class Inner public constructor() {
    public fun outer(): Double = side
  }

  public object Registry {
    public val names: List<String> = listOf("a")
  }
}

public class Plain public constructor()

public class Explicit public constructor(x: Int)

public data class Point(public val x: Int, public val y: Int)

public enum class Color(public val rgb: Int) {
  RED(1),
  GREEN(2);

  public fun hex(): String = "#$rgb"
}

public enum class Kept public constructor(val code: Int) {
  ONE(1)
}

public sealed class Result public constructor() {
  public class Success public constructor(public val value: Int) : Result()
}

public open class Parent {
  protected open val secret: Int = 1
  protected open fun widened(): Int = 1
}

public class Child : Parent() {
  public override val secret: Int = 2
    public get
  public override fun widened(): Int = 2
  override var label: String = ""
    public set
}

public interface Bodyless {
  public val value: Int
    public get
  public var mutable: Int
    public set
}

public object Constants {
  public const val LIMIT: Int = 1
    public get
  @JvmField public val exposed: Int = 1
    public get
}

public val String.extension: Int
  public get

public val delegated: Int by lazy { 1 }
  public get

public internal fun conflicting(): Int = 1

fun local() {
  public fun nested(): Int = 1
  public val value: Int = 2
}

public /* about the function */ fun commented() {}

public // about the line
fun lineCommented() {}

@Suppress("unused") public /* inline */ inline fun annotated() {}

/** Documented. */
public // about the class
class Documented

context(scope: Scope) public /* scoped */ fun scoped() {}

public class CommentedConstructor public /* why */ constructor(x: Int)

public class LineCommentedConstructor public // why
constructor(x: Int)

public class CommentedParameters(public /* first */ val x: Int, public // second
  val y: Int)

public class CommentedAccessors {
  public var y: Int = 1
    public /* kept accessor */ get
  public var z: Int = 1
    public // with a body
    set(value) {
      field = value + 1
    }
}
