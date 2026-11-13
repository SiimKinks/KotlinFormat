package fixtures

context(a: A)
val h: Int get() = 1

context(a: A, b: B)
fun g() {}

context(_: Logger, @Named("io") scope: CoroutineScope)
fun launchAll() {}

context(Logger, Map<String, Int>)
fun receivers() {}

context(a@Logger)
fun labeled() {}

context(logger: Logger)
fun trailingComma() {}

@Suppress("unused")
context(scope: Scope)
suspend fun annotated() {}

context(scope: Scope)
class Scoped {
  context(scope: Scope)
  constructor(x: Int)

  context(scope: Scope)
  val name get() = "scoped"

  context(
    firstVeryLongContextParameterName: FirstVeryLongContextType<WithTypeArgument>,
    secondContext: SecondVeryLongType
  )
  fun long() {}
}

context(
  logger: Logger, // writes progress
  /* shared */ scope: Scope
)
fun commented() {}

context(
  // the only context
  logger: Logger
)
val own get() = 1

context /* receiver */ (logger: Logger)
fun beforeList() {}

val handler: context(Logger) (Int) -> Unit = {}

fun run(
  block: context(logger: Logger, Scope) String.() -> Unit
) {}

fun longType(
  block: context(firstVeryLongContextParameterName: FirstVeryLongContextType, secondName: SecondVeryLongType) () -> Unit
) {}
