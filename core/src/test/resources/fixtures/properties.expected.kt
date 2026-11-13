class Environment {
  val name: String = ""
  val isSubmodule get() = !submoduleName.isNullOrEmpty()
  val display: String get() = "$name#$id"

  val activeNames: List<String> get() = users
    .filter { it.active }
    .map(User::name)

  val summary
    get() = "Environment $name with ${submoduleDatabases.size} submodules and ${transformerElements.size} transformers"

  var counter: Int = 0
    private set

  var label: String = ""
    set(value) {
      field = value.trim()
    }

  var cached: Value? = null
    get() {
      val current = field ?: load()
      field = current
      return current
    }
    set(value) {
      field = value
      notifyChanged()
    }

  val items: List<String>
    field = mutableListOf()

  val lazyValue by lazy {
    compute()
  }

  var slots: Array<S?>? = null // Allocated when needed.
    private set

  var rootCause: Throwable? // Kept even when sealed.
    get() = _rootCause.value
    set(value) {
      _rootCause.value = value
    }

  val context: CoroutineContext? // Can be null.
    // Used by the debugger via reflection.
    get() = _context.get()

  val activityRule: ActivityTestRule<MainActivity>
    @Rule
    get() = ActivityTestRule(MainActivity::class.java)

  val rootLayout: Int
    @LayoutRes
    get

  var sanitize: Boolean
    get() = DebugProbesImpl.sanitize
    @Suppress("INVISIBLE_SETTER") // Required in K2.
    set(value) {
      DebugProbesImpl.sanitize = value
    }
}

class LambdaValues {
  private val onSelectCancellationUnlockConstructor: OnCancellationConstructor =
      { _: SelectInstance<*>, owner: Any?, _: Any? ->
        { _, _, _ ->
          unlock(owner)
        }
      }

  private val handler: CompletionHandler = { cause: Throwable? ->
    complete(cause)
  }

  private val longLambdaWithoutParametersThatStaysOnTheEqualsLineBecauseItsBraceFits: () -> Unit = {
    unlock(owner)
  }

  fun selectCancellationUnlockConstructorWithAVeryLongNameForTheExpressionBody() =
      { _: SelectInstance<*>, owner: Any? ->
        unlock(owner)
      }
}

val <
  TFirstVeryLongTypeParameterName,
  TSecondVeryLongTypeParameterName,
  TThirdVeryLongTypeParameterName,
  TFourth
> TFirstVeryLongTypeParameterName.size: Int where TFourth : Any,
                                                  TSecondVeryLongTypeParameterName : Comparable<TFourth>
  get() {
    check(isNotEmpty())
    return count()
  }

val <
  TFirstVeryLongTypeParameterName,
  TSecondVeryLongTypeParameterName,
  TThirdVeryLongTypeParameterName
> TFirstVeryLongTypeParameterName.name: Int
    where TFirstVeryLongTypeParameterName : Any,
          TSecondVeryLongTypeParameterName : Comparable<TSecondVeryLongTypeParameterNameLongerAndLongerAndLonger>
  get() = size
