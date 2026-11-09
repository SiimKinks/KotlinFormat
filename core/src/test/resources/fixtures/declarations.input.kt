package   com.example.declarations

import com.example.Base
/**
     * A user.
     *
     * Second paragraph.
     */
@Suppress("unused")   data   class User(val id:Long,   val name : String = "anonymous",
                                    private val tags: List<String>) :   Base(id),   Comparable<User>
{


  val   display: String   get() = "$name#$id"


  val items: List<String>   field = mutableListOf()

  var counter: Int = 0
    private set


  init   { require(id > 0) ; counter++ }

  constructor(name: String) : this(id = 1, name = name, tags = emptyList()) {
      counter = 1
  }

  override   fun compareTo(other: User): Int   =   id.compareTo(other.id)

  @JvmStatic fun <T : Any> T.describe(prefix: String,): String {
    val text = """
      prefix=$prefix
        value=$this
    """.trimIndent()   // keep raw string
    return text
  }

  // standalone comment

  companion   object   :   Factory {
    const val   DEFAULT_ID = 1L
  }
}

interface   Factory

fun interface Callback { fun invoke(value: Int) }
object   Empty   {   }

fun main() { val user = User("x");   println(user) }

private fun aVeryLongFunctionNameThatForcesBreaking(firstParameter: String, secondParameter: Int, thirdParameter: Boolean): Unit = Unit

enum class Color { RED, GREEN, BLUE }

class CommentsAfterEquals {
  val sameLine = // Same line.
    value
  val ownLine =
    // Own line.
    value
  val inline = /* Inline. */ value
  fun isMissing(): Boolean =
    // Not checking `this`, as it may be wrapped.
    this.immediate is MissingMainCoroutineDispatcher
}

class BracketedAnnotations {
  @get:[Rule]
  val rule = TestRule()
  @[Rule  Named("x")]
  val both = TestRule()
  @Benchmark
  fun `10xConcurrency flows`() = `flatten merge`()
}
