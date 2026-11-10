package fixtures

class BinaryOperators {
  fun short() {
    val total = price * quantity + shipping - discount
    val inRange = index in 0 .. lastIndex && index !in skipped
    val same = left == right || left === right
    val until = (0 ..< count).toList()
  }

  fun ranges(steps: List<Step>) {
    val digits = (0 .. 9).toList()
    val indices = 0 ..< count
    val retained = (latestVersion - 9 .. latestVersion).map { "$prefix$it.sql" }
    val covered = steps.filter { it.toVersion in (fromVersion + 1) .. toVersion }
    val sampled = (1L .. iterations step 4).toList()
    val reversed = lastIndex downTo 0
    val message = "Expected a value in 0..$limit"
  }

  fun long(request: Request) {
    val message = formatRequestHeader(request.method, request.path) +
        formatRequestBody(request.body, request.contentType)
    val position = header.height +
        rowHeight * index +
        divider.thickness * (index - 1) +
        paddingTop +
        paddingBottom +
        marginTop
    val flags = (permissionsMask shl PERMISSION_SHIFT_BITS) or
        (visibilityMask shl VISIBILITY_SHIFT_BITS) or
        ownerFlagsForCurrentUser
    val visibleRange = layoutInfo.firstVisibleItemIndex.coerceAtLeast(0) until
        layoutInfo.lastVisibleItemIndex.coerceAtMost(items.lastIndex)
    val allowed = request.headers["X-Requested-Role"]?.lowercase() in
        configuration.security.allowedRolesForEndpoint(request.path)
    var expected = expectedBase +
        "LEFT JOIN main.entity_with_relationship ON " + // the join
        "entity_with_relationship.related_entity!=entity_with_relationship.related_entity "
    expected += "WHERE entity_with_relationship.related_entity IS NOT NULL AND entity_with_relationship.id > 0"
  }

  fun multiLineFirstOperand() {
    val all = localUsers
          .filter { it.active }
          .map(User::id) +
        remoteUsers
          .filter { it.active }
          .map(User::id) +
        cachedUsers.map(User::id)
    val ready = configuration
          .modules
          .filter { it.enabled }
          .all { it.isInitialized } &&
        session.isActive &&
        !session.isExpired
    val scenarios = uniqueInsertCases.map { modelCase ->
          log(modelCase)
          ignoredBulkInsert(modelCase)
        } +
        recursiveUpdateConflictCases.map { modelCase ->
          log(modelCase)
          missingRecursiveUpdate(modelCase)
        }
  }

  fun pairs() = mapOf(
    "checkout.payment.confirmation" to PaymentConfirmationScreen(
      orderId,
      paymentMethod,
      showReceipt,
      analyticsTracker,
      logger
    ),
    "home" to HomeScreen()
  )

  fun blocks() {
    val scope = CoroutineScope(
      SupervisorJob() +
          Dispatchers.Main +
          CoroutineExceptionHandler { _, e ->
            caughtException = e
          }
    )
    val statement = mock<SQLiteStatement> {
      on {
        getLong(0)
      } doReturn 8L
    }
    val joined = pool.on(owner) {
      pool.shareOwner()
    } === owner
    val rows = petRows EXCEPT petRows.mapTo { owner, name ->
      Row2(owner, name)
    }
    val hash = 31 * rowResult +
        when (cell) {
          is ByteArray -> cell.contentHashCode()
          else -> cell.hashCode()
        }
  }

  fun namedArgumentCalls() {
    val same = normalizeSql(
      schema = from.schema,
      ownTableName = from.name,
      renames = emptyMap()
    ) == normalizeSql(
      schema = to.schema,
      ownTableName = to.name,
      renames = renames
    )
    val inserted = operations.insert(
      adapter = childAdapter,
      entity = it
    ) != EntityInsertResult.Ignored
  }

  fun brokenChains() {
    val cacheRedirectorEnabled = System
      .getenv("CACHE_REDIRECTOR")
      ?.toBoolean() == true
    val sorted = versions == versions
      .distinct()
      .sorted()
  }

  fun callReceivers() {
    val sdk = listOf("ANDROID_HOME", "ANDROID_SDK_ROOT")
          .mapNotNull(System::getenv) +
        configuredProperties.mapNotNull { it.getProperty("sdk.dir") }
    val steps = viewProcessingSteps(environment)
          .map { step ->
            when (step) {
              is ViewCollectionStep -> step.observing {
                ready += it == Continue
              }
              else -> step
            }
          } +
        GeneratedSourceStep(
          environment = environment,
          fileName = "LaterMetadata"
        )
  }

  fun commentsBeforeOperators() {
    val benchmarkTargets = targets.filter {
      it.name != "metadata" &&
          // Doesn't work, so it is skipped for now.
          !it.name.contains("wasm") &&
          !it.name.contains("js")
    }
    checkPoolThreadsCreated(21 /* Blocking tasks and one for the CPU. */ .. 20 + CORES_COUNT)
    val range = 1 .. /* Inline. */ 2
  }
}
