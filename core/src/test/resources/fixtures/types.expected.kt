val a: Map.Entry<out K, *>? = null
val b: suspend String.(Int, name: B) -> Unit = TODO()
val c: (() -> Unit)? = null
val d: @Composable () -> Unit = TODO()

fun <reified T : Any, in R> f(): T & Any where T : Comparable<T>, R : Any = TODO()

val g: (A) = TODO()
val h = listOf<Int>()
typealias Handler = (Request) -> Response

fun <T> List<T>.second(): T = this[1]

class Box<out T : Any>(val value: T)

fun f(map: Map<String, List<Int>>, x: Int): Int = x

val handlers: Map<String, (request: HttpRequest, response: HttpResponse, context: RequestContext) -> Unit> = emptyMap()
val registry: MutableMap<Class<out ViewModel>, Provider<ViewModel>> =
    mutableMapOf<Class<out ViewModel>, Provider<ViewModel>>()

class Repository {
  fun observeUsersWithPreferences(
    scope: CoroutineScope,
    filter: UserFilter
  ): StateFlow<Map<UserId, List<Preference>>> = TODO()

  fun load(
    id: Long
  ): Map<String, Map<String, Map<String, Map<String, Map<String, Map<String, Map<String, List<Int>>>>>>>> = TODO()

  fun <Key : Comparable<Key>, Value : Serializable, Output : Collection<Value>> groupAll(
    input: Map<Key, Value>
  ): Output = TODO()

  fun register(
    callback: (event: LifecycleEvent, owner: LifecycleOwner, previousState: Lifecycle.State) -> Unit
  ) = Unit
}

class Screen {
  private val transformations =
      emptyMap<NavigationDestination, (previous: ScreenState, event: NavigationEvent) -> ScreenState>()

  fun interface Reducer<
    State : Any,
    Event : Any,
    Effect : Any,
    Dependencies : ReducerDependencies,
    Output : ReducerOutput<State, Effect>
  > {
    fun reduce(state: State, event: Event): Output
  }

  fun subscribe(
    onEvent: suspend (
      event: LifecycleEvent,
      owner: LifecycleOwner,
      previousState: Lifecycle.State,
      nextState: Lifecycle.State
    ) -> Unit
  ) = Unit

  val callback: Map<String, /* key */ Int> = emptyMap()
}

private typealias BooleanOperator = (
  SqlExpression<Boolean, *, *>,
  SqlExpression<Boolean, *, *>
) -> SqlExpression<Boolean, SqlNullable, Boolean?>

internal typealias OnCancellationConstructor = (
  select: SelectInstance<*>,
  param: Any?,
  internalResult: Any?
) -> (Throwable, Any?, CoroutineContext) -> Unit

typealias NodeFlowWithFallbackFromRoot<MainFlowInput, FallbackFlowInput, MainFlowEndNode> =
    NodeFlowWithFallback<RootNode, MainFlowInput, FallbackFlowInput, MainFlowEndNode>

private interface StackTraceRecoverableWithTypeBounds<E>
    where E : Throwable,
          E : StackTraceRecoverableWithTypeBounds<E>,
          E : Comparable<E> {
  fun copy(): E?
}

fun <T> UseCase<Flowable<T>>.subscribe(
  subscriber: DisposableSubscriber<T>
): Disposable = invoke()
  .subscribeWith(subscriber)

fun <K, V> contents(
  map: ScatterMap<K, V>,
  filter: (K) -> Boolean
) = mutableMapOf<K, V>().apply {
  map.forEach { key, value ->
    this[key] = value
  }
}

fun lambdaTypes() = run {
  items.forEach { (key, value): Map.Entry<String, Int> ->
    println(key)
  }
  handlers.forEach { handler: Handler<Int> -> handler.handle() }
}

class Copier {
  fun <T> copyWhenGreaterThanThreshold(
    list: List<T>,
    threshold: T
  ): List<String> where T : CharSequence,
                        T : Comparable<T> = list
}
