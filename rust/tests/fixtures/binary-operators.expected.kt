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
    val flags = (
      (permissionsMask shl PERMISSION_SHIFT_BITS)
          or (visibilityMask shl VISIBILITY_SHIFT_BITS)
          or ownerFlagsForCurrentUser
    )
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

  fun trailingValues() {
    val line = substring(0, offset)
      .count { it == '\n' } + 1
    val children = node
      .childNodes()
      .filter(ASTNode::isCommentNextToAnnotation)
      .toList() + braced
    val capacity = size
      .coerceAtLeast(MIN_CAPACITY / 4)
      .takeHighestOneBit() * 4
    val modules = generated
      .submoduleNames
      .orEmpty()
      .asList() - release.databaseId
    val message = try {
      toAwait.await()
    } catch (e: TestException) {
      e.message!!
    } + "K"
    val arguments = listOf(
      namedArgument(
        name = "connection",
        value = "connection"
      ),
      namedArgument(
        name = "schema",
        value = "this"
      )
    ) + extra
    val inputs = fixture
          .task
          .committedInputs
          .toSet() -
        originalInputs.toSet()
    val three = items
          .filter { it.active }
          .map(User::id) +
        first +
        second
    val commented = items
          .filter { it.active }
          .map(User::id) +
        /* why */ extra
    val tooLong = items
      .filter { it.active }
      .map { it.identifierOfTheUserWithAVeryLongPropertyNameThatFillsTheLineAlmostCompletely } +
        additionalIdentifiersOfUsers
  }

  fun wideLogical(): Boolean {
    val small = a == null || b == null || c
    val two = builder.hasKDocAfterCode &&
        outputFile.kdocsAfterCode() < laidOutFile.kdocsAfterCode()
    val atLimit = firstOperandIsHere && secondOperandIsHere && thirdOperandIsHereAt
    val overLimit = firstOperandIsHere &&
        secondOperandIsHere &&
        thirdOperandIsHereAtX
    val cancelled = state is CompletedExceptionally ||
        (state is Finishing && state.isCancelling)
    val notNull = notNull ||
        (id && (sqlType == INTEGER.name || table.isWithoutRowId))
    val valid = (
          user.active &&
          user.verified &&
          user.email.endsWith("@example.com")
        ) ||
        user.isAdmin
    val latest = files.filter { file ->
      file.isFile &&
          file.name.startsWith("latest_") &&
          file.name.endsWith(".struct")
    }
    check(
      segment === receiveSegment.value ||
          segment === sendSegment.value ||
          segment === bufferEndSegment.value
    )
    if (
      newContext == this.context &&
      newCapacity == this.capacity &&
      newOverflow == this.onBufferOverflow
    ) {
      return true
    }
    if (
      state !is Incomplete ||
      (state is Finishing && state.isCompleting) ||
      somethingElseThatMakesItWide
    ) {
      skip()
    }
    if (seconds < limit || (seconds == limit && nano < maxNanos)) {
      return false
    }
    return next == null ||
        next.elementType in listClosers ||
        next.elementType == KtTokens.SEMICOLON
  }

  fun PsiElement.isKeywordName(): Boolean = (unwrapped() as? KtNameReferenceExpression)
    ?.getReferencedName() in keywordNames

  val unchanged: Boolean = formattedSourceOfTheWholeFileAfterLayout
    .withoutTrailingWhitespaceAndLineBreaks() == originalSource

  fun chainBeforeComparison(): Boolean {
    val fits = formattedSourceOfTheWholeFile.withoutTrailingWhitespace() == originalSource
    val allowed = request.headers["X-Requested-Role"]?.lowercase() in
        configuration.security.allowedRolesForEndpoint(request.path)
    val sum = formattedSourceOfTheWholeFileAfterLayout
      .withoutTrailingWhitespaceAndLineBreaks()
      .length + trailingLength
    return templateModules
      .count { invocationRootPackageFile.findChild(it.packageName) != null } < registeredModules.size
  }

  val isParenthesizedNames get() =
      node.findChildByType(KtTokens.LPAR) != null &&
      entries.none { entry ->
        entry
          .node
          .childList()
          .any { it.elementType in fullFormEntryTokens }
      }

  fun operandThatAlwaysBreaks(): Boolean {
    val wide = (!parenthesized || node.logicalOperandCount() > 2) &&
        (
          Doc.Concat(built)
            .flatWidth()
            ?: Int.MAX_VALUE
        ) + extra > SHORT
    return wide
  }

  fun wideLogicalPairs(): Boolean {
    val pairAtLimit = firstOperandIsHereAndItIsLong && secondOperandIsHereAtTheLimitXXX
    val pairOverLimit = firstOperandIsHereAndItIsLong &&
        secondOperandIsHereOverTheLimitXX
    val inParentheses =
        (node.elementType == KtTokens.LBRACE || node.elementType == KtTokens.RBRACE) &&
        closed
    val imports = importDirectives.any {
      it.importedName?.asString() == name &&
          it.importedFqName?.asString() != fqName
    }
    if (
      properties.isNotEmpty() &&
      properties.all(RoundPropertyShape::isMutable)
    ) {
      return false
    }
    while (
      index < source.length &&
      source[index].isWhitespaceOrLineBreakCharacter()
    ) {
      index++
    }
    enabled = featureFlags.isEnabled(FEATURE_NEW_CHECKOUT) &&
        user.hasCompletedOnboarding
    hasPersistentTableOrIndexChangesInThisRelease =
        changedTransitionsOfThisRelease.isNotEmpty() ||
        renamedTables.isNotEmpty()
    return when {
      element is ExecutorService &&
          type.name == "java.util.concurrent.Executors.DelegatedExecutorService" -> false
      else -> true
    }
  }

  fun bodyAtLimit() = firstOperandThatEndsTheFirstLineAtLimitXXX &&
      secondOperandIsHere &&
      thirdOperandIsHere

  fun bodyOverLimit() =
      firstOperandThatEndsTheFirstLineOverLimit &&
      secondOperandIsHere &&
      thirdOperandIsHere

  fun PsiElement.isBranchBrace() =
      (node.elementType == KtTokens.LBRACE || node.elementType == KtTokens.RBRACE) &&
      (parent as? KtBlockExpression)?.isSingleStatementBranch() == true

  fun inTransactionOf(
    connection: DbConnection,
    owner: TransactionOwner
  ) = ReactiveAdapterSupport.installedTransactionOwner(connection) != null &&
      transactionOwnerOf(connection) != null

  fun sameSchemaAs(other: DatabaseStructure) = tables.sameSchemaAs(
        other = other.tables,
        strict = true
      ) &&
      indices.sameSchemaAs(other.indices)

  val serializedValueCanBeNull: Boolean get() =
      referencedIdTransformer?.serializedTypeCanBeNull == true ||
      referencedIdRelationship?.databaseValueCanBeNull == true

  val hasPersistentTableOrIndexChanges =
      changedTransitions.isNotEmpty() ||
      renamedTables.isNotEmpty() ||
      newTables.isNotEmpty()

  fun PsiElement?.isListSeparator(): Boolean = this
        ?.node
        ?.elementType == KtTokens.COMMA ||
      this
        ?.node
        ?.elementType == KtTokens.ARROW

  fun KtTypeReference.clashesWithArrow(): Boolean =
      text.endsWith(")") ||
      node
        .leaves()
        .any { it.elementType == KtTokens.ARROW }

  fun operandsInCondition() {
    if (
      this
        ?.node
        ?.elementType == KtTokens.COMMA ||
      this
        ?.node
        ?.elementType == KtTokens.ARROW
    ) {
      return
    }
  }

  val shouldGenerate get() = tables.isNotEmpty() ||
      views.isNotEmpty() ||
      submodules.isNotEmpty()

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
