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
      whenPushing(
        arrayOf(ROOT_VIEW, CONSUMING_VIEW, CONTRIBUTING_VIEW)
      ) {
        whenPushing(
          CONTRIBUTING_VIEW,
          CONTRIBUTING_VIEW.name to firstRootViewNodeId
        ) {
          val expectedStackOrder = arrayOf(
            ViewDetails.RootView::class.java,
            ViewDetails.ContributingView::class.java
          )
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
  ) = DatabaseStructure(
    parentColumns.map(ColumnStructure::table),
    childParent
  )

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

internal fun CoroutineContext.inTransactionOf(
  connection: DbConnection
) = ReactiveAdapterSupport.installedTransactionOwner(connection) != null &&
    transactionOwnerOf(connection) != null

private fun TableElement.isAlwaysSelected(
  column: ColumnElement
) = column in partialRequiredColumns &&
    (column.relationship == null || column.relationship.read == ID_ONLY)

override fun areContentsTheSame(
  oldItemPosition: Int,
  newItemPosition: Int
): Boolean = old[oldItemPosition] == new[newItemPosition]

private fun requiredChildId(
  generatedRelationshipIds: Map<String, Long>
) = generatedRelationshipIds["child"]
  ?: throw OperationFailedException("""Relationship "child" resolved to a NULL ID""")

private fun mainException(e: Throwable): Boolean =
    e is IllegalStateException &&
    e.message
      ?.contains("Module with the Main dispatcher is missing")
      ?: false

private fun getOrPromoteCancellingList(
  state: Incomplete
): NodeList? = state
  .list
  ?: when (state) {
    is Empty -> NodeList()
    else -> error("State should have list: $state")
  }

private fun getOrPromoteCancellingList(
  state: Incomplete,
  other: Incomplete
): NodeList? = state
  .list
  ?: run {
    foo()
    bar()
  }

private fun getOrPromoteCancellingList(
  state: Incomplete
): NodeList? = list
  ?: when (state) {
    is Empty -> NodeList()
    else -> error("State should have list: $state")
  }

private fun getOrPromote(state: Incomplete): NodeList? = state
  .list
  ?: when (state) {
    is Empty -> NodeList()
    else -> error("State: $state")
  }

class LongNames {
  fun executeWithInsertFallbackConflictAndDefaultAlgorithmThrowsConstraintFailureAndRestoresSnapshot() =
      assertInsertConflict(
        modelCase = modelCase,
        terminal = EXECUTE
      )

  fun recursiveUpdateWithConflictIgnoreAndMissingImmutableLeafReturnsFalseWithoutRefresh() =
      assertMissingImmutableLeafUpdate(modelCase = modelCase)

  fun `collecting emits the rows and again after each write to a queried table but not to other tables`() =
      runBlocking {
        val names = collectUnconfined(authorNames(connection))
        names.cancel()
      }

  fun shortName() = assertInsertConflict(
    modelCase = modelCase,
    terminal = EXECUTE,
    expected = listOf(first, second)
  )

  fun withParameters(
    modelCase: ModelCase,
    terminal: Terminal,
    expected: List<Row>
  ) = assertInsertConflict(modelCase, terminal)
}

fun <H : Any, R, E : SqlNullability, RN : SqlNullability> EncodingType<H, R, E, RN>.nullBypassParameterEncoding() =
    nullBypassEncoding()

fun observe(table: Table<*>, tables: Array<out Table<*>>) = copy(
  tables = tables,
  primary = table
)

fun observed(
  table: Table<*>,
  tables: Array<out Table<*>>
) = copy(
  tables = tables,
  primary = table
)

fun AppComponents.start(app: Application): AppComponent = apply {
  inject(app)
  lifecycleManager()
}

fun AnAppComponent.start(
  app: Application
): AppComponent = apply {
  inject(app)
  lifecycleManager()
}

fun fail(
  description: String
): Nothing = throw InvalidConfigException(
  line = line,
  description = description
)
