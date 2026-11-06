public fun <T> Flow<T>.takeWhile(
  predicate: suspend (T) -> Boolean
): Flow<T> = flow {
  val collector = TakeWhileCollector(this, predicate)
  collect(collector)
}

override fun authCredentials(
  userName: String,
  password: String
): Single<Boolean> = Single.fromCallable { password == "psw" }

fun f(x: Int) = flow {
  emit(x)
  emit(x + 1)
}

public fun <T : Any> Flow<T?>.filterNotNullValues(): Flow<T> = transform<T?, T> { value ->
  if (value != null) return@transform emit(value)
}

private suspend fun emitSuspend(
  value: T
) = suspendCancellableCoroutine<Unit> sc@{ cont ->
  var resumes: Array<Continuation<Unit>?> = EMPTY_RESUMES
  cont.resume(Unit)
}

fun g(x: Int) = launch(start = CoroutineStart.LAZY) {
  select<Unit> {
    onReceive(channel) { value ->
      println("received a value that is long $value $value $value")
    }
  }
}

fun readerConnections(count: Int) = apply {
  require(count >= 0) { "Reader connection count cannot be negative: $count" }
  readerConnections = count
}

class Expressions {
  class Coalesce(val elements: List<Expression>) : Expression {
    override fun outerJoinNull(
      context: SqlRenderingContext
    ) = elements.firstNotNullOfOrNull { it.outerJoinNull(context) }
  }
}

fun t() {
  val job = launch(
    start = CoroutineStart.UNDISPATCHED
  ) {
    select<Unit> {
      channel.onReceiveCatching {
        expectUnreached()
      }
    }
  }
}

class ViewManagerTest {
  fun pushing() {
    withAttachedRootView {
      whenPushing(arrayOf(ROOT_VIEW, CONSUMING_VIEW, CONTRIBUTING_VIEW)) {
        whenPushing(
          CONTRIBUTING_VIEW,
          CONTRIBUTING_VIEW.name to firstRootViewNodeId
        ) {
          val expectedStackOrder = arrayOf(ViewDetails.RootView::class.java, ViewDetails.ContributingView::class.java)
          assertStackOrder(expectedStackOrder)
        }
      }
    }
  }
}

class Matchers {
  public override fun matchesSafely(
    textView: TextInputLayout
  ): Boolean = stringMatcher.matches(textView.error.toString())

  open fun asStream(
    rootNode: RootNode,
    inputData: Input
  ): Maybe<FlowableNode> = (this(rootNode, inputData) as FlowStep<FlowableNode>).flowStream

  fun structure(
    parentColumns: List<ColumnStructure>,
    childParent: ColumnStructure
  ) = DatabaseStructure(parentColumns.map(ColumnStructure::table), childParent)

  override fun productItem(): ProductItem = ProductItem(
    id = id,
    name = name,
    description = description,
    price = price
  )

  override fun create(): Flowable<String> = Flowable.create<String>(
    { subscriptionActivations++ },
    BackpressureStrategy.BUFFER
  )
}

fun subscribe(
  input: Input,
  observer: Observer
): Disposable = invoke(input)
  .subscribeWith(observer)

fun names(users: List<User>) = listOf(first, second)
  .map(User::name)
