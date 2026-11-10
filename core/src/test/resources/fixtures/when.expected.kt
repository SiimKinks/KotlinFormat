class Examples {
  fun subjects(value: Any?, state: State) {
    when (value) {
      null -> skip()
      else -> keep(value)
    }
    when {
      state.ready -> start()
      else -> stop()
    }
    when (val current = state.current) {
      null -> skip()
      else -> keep(current)
    }
  }

  fun conditions(value: Any?): String = when (value) {
    is String -> "string"
    !is Number -> "other"
    in 1 .. 9 -> "digit"
    !in validRange -> "invalid"
    else -> "number"
  }

  fun severalConditions(
    step: Int,
    value: Any?,
    storageType: SqlStorageType
  ): Boolean {
    val isVisible = when (type) {
      USE_CASE,
      SHARED_USE_CASE -> false
      INTERACTION_USE_CASE -> true
    }
    when (step % 13) {
      0,
      1,
      2 -> put(step)
      7,
      8 -> remove(step)
    }
    when (value) {
      is Byte,
      is Short,
      is Int,
      is Long -> bindLong(value)
      is Float,
      is Double -> bindDouble(value)
      null,
      "" -> bindNull()
      in 1 .. 9,
      !in validRange -> bindRange()
    }
    return when (storageType) {
      SqlStorageType.BYTE_ARRAY,
      SqlStorageType.BOXED_BYTE_ARRAY,
      SqlStorageType.BYTE -> addStatement(
        "statement.bindBlob(%L, %L)",
        parameterIndex,
        column.databaseWriteValue(value)
      )
      SqlStorageType.STRING -> true
      else -> false
    }
  }

  fun logicalConditions(step: Step, index: Int) {
    when {
      done || isDisposed -> onError(error)
      done || isDisposed -> onError(error)
      !isCompanion && !isStatic -> errorQuery(
        message = "not static",
        symbol = declaration
      )
      preserveQuotedValues && token.quotedIdentifier -> "quoted"
      preserveQuotedValues && token.quotedIdentifier -> "quoted"
      compound != null &&
          orderings.isEmpty() &&
          limit == null &&
          offset == null -> copy(
            compound = Compound(
              first = compound.first,
              arms = compound.arms + next
            )
          )
      closing != ']' &&
          index < sql.length &&
          sql[index] == closing -> {
            value.append(closing)
            index++
          }
      (isView && step is ViewCollectionStep) ||
          (!isView && step is ModelCollectionStep) -> step.observing {
            deferred += it is Deferred
          }
      character.isWhitespace() ||
          (!hasToken && character == '\uFEFF') -> Unit
      registeredDispatcher.isDispatchNeeded(coroutineContext) &&
          pendingContinuationsQueue.isNotEmptyAfterCleanup() -> dispatchAll()
      (mode == Mode.FIRST_OR_DEFAULT || mode == Mode.SINGLE_OR_DEFAULT) -> cont.resume(default as T)
      else -> step
    }
    when (value) {
      in firstRange,
      isReadyForTheNextStep && isStillActiveAfterTheLastStep -> run()
    }
  }

  fun bodies(event: Event, msg: Message, nullness: Nullness) {
    when (event) {
      is Started -> pongRef.tell(
        message = Ball(0),
        recipient = self
      )
      is Named -> reporter.error(
        "belongsToIndex '${membership.indexName}' is only valid on a persisted property of a @Table",
        membership.property
      )
      is Chained -> assertWithMessage("${case.label}: put $step")
        .that(actual.put(key))
        .isEqualTo(expected.put(key))
      is Stopped -> {
        context.stop(self)
        log(event)
      }
      is Ball -> if (msg.count >= N_MESSAGES) {
        sender.tell(Stop(), self)
        context.stop(self)
      } else {
        sender.tell(Ball(msg.count + 1), self)
      }
      is Column -> when (nullness) {
        Nullness.Nullable -> value.node
        Nullness.NotNull -> add(output)
      }
      is Listening -> events.subscribe { item ->
        log(item)
        handle(item)
      }
      is Empty -> {}
      is Short -> if (ready) start()
      is Failed -> throw IllegalStateException("failed")
      is Done -> return
    }
  }

  fun blankLines(event: Event) = when (event) {
    is Started -> start()

    is Stopped -> stop()
    else -> Unit
  }

  fun assigned(type: UseCaseType): Int {
    val count = when (type) {
      USE_CASE -> 1
      else -> 0
    }
    return count +
        when (type) {
          USE_CASE -> 1
          else -> 0
        }
  }

  override fun getNrOfTables(
    moduleName: String?
  ) = when (moduleName) {
    null -> tableCount
    else -> submoduleTableCounts.getValue(moduleName)
  }

  private fun SqlStorageType.cursorReadForTheColumnWithAVeryLongName(
    index: Int,
    column: Column
  ) = when (this) {
    SqlStorageType.LONG -> CodeBlock.of("cursor.getLong(index)")
    else -> null
  }
}
