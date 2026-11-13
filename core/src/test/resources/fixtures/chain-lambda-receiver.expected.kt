fun nameLengths() {
  flowOf(1, 2, 3).transform {
    emit(it)
    emit(it)
  }
  flowOf(1, 2, 3).mapNotNull {
    log(it)
    it.takeIf(::valid)
  }
  flowOf(1, 2, 3)
    .associateBy {
      log(it)
      it.id
    }
  flowOf(1, 2, 3)
    .collectLatest {
      delay(it)
      emit(it)
    }
}

fun typeArguments() {
  flowOf(1).transform<Int, Long> {
    emit(it.toLong())
    emit(0L)
  }
  flowOf(1)
    .flatMapLatest<Int, Long> {
      log(it)
      flowOf(it.toLong())
    }
}

fun safeCalls() {
  findUser(id)?.let {
    log(it)
    show(it)
  }
  findUser(id)
    ?.flatMapObservable {
      log(it)
      observe(it)
    }
}

fun argumentsBreak() {
  verify(downgrader).onDowngrade(
    database = database,
    oldVersion = 2,
    newVersion = 1
  )
  verify(downgrader).onDatabaseDowngrade(
    database = database,
    oldVersion = 2,
    newVersion = 1
  )
  assertThat(outcomes).containsExactly(
    Outcome(
      joined = true,
      failure = null
    )
  )
  assertThat(outcomes).containsExactlyElementsOf(
    Outcome(
      joined = true,
      failure = null
    )
  )
}

fun propertyLinks() {
  getClient().messages.forEach {
    log(it)
    show(it)
  }
  getClient()
    .messages
    .flatMapObservable {
      log(it)
      observe(it)
    }
}
