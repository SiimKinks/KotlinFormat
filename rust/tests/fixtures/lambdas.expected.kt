package com.example.lambdas

fun lambdas() {
  items.forEach { item ->
    println(item)
  }
  items.filter {
    it.active &&
        it.verified &&
        it.email.endsWith("@example.com") &&
        it.createdAt > threshold &&
        it.score > 10
  }
  items.filter { it.active && it.verified }
  dialog(
    title = "Delete",
    message = "Are you sure?"
  ) { confirmed ->
    if (confirmed) delete()
  }
  dialog(
    title = "Delete",
    message = "Are you sure?"
  ) {}
  withContext(Dispatchers.IO) {
    database.load(key)
  }
  transaction(database) {
    insert(user)
    insert(profile)
  }
  items.forEach { item -> // log every item
    log(item)
  }
}

fun logical() {
  val valid = (
        user.active &&
        user.verified &&
        user.email.endsWith("@example.com") &&
        user.createdAt > threshold
      ) ||
      user.isAdmin
  val ok = (a && b) || c
  val label = (
    (
      user.active &&
      user.verified &&
      user.email.endsWith("@example.com") &&
      user.createdAt > threshold
    ) ||
    user.isAdmin
  )
  .toString()
  .uppercase()
  val text = (a || b).toString()
  val owner = (
        user.active &&
        user.verified &&
        user.email.endsWith("@example.com")
      ) ||
      user.isAdmin ||
      user.hasRole(Role.OWNER)
  val middle = user.isAdmin ||
      (
        user.active &&
        user.verified &&
        user.email.endsWith("@example.com") &&
        user.createdAt > threshold
      )
  val enabled = featureFlags.isEnabled(FEATURE_NEW_CHECKOUT) &&
      user.hasCompletedOnboarding &&
      !user.isBlocked &&
      cart.isNotEmpty()
}

fun actionsAndTransforms() {
  val user = withContext(Dispatchers.IO) {
    database.load(key)
  }
  callback {
    work()
  }
  view.apply {
    visible = true
  }
  val names = items.map { it.name }
  val domain = items.map { it.toDomain() }
  val total = items.fold(0) { acc, item -> acc + item.count }
  val any = items.any { it.id == selectedId }
  val pairs = items.map { (key, value) -> key to value }
  val single = Single.fromCallable { response }
  val comparator = Comparator<User> { a, b -> a.name.compareTo(b.name) }
  val short = (a && b) || (c && d)
}

fun bodiesAfterBrokenArguments() {
  check(project.plugins.hasPlugin(KSP_PLUGIN_ID)) {
    "SqliteMagic KSP plugin requires '$KSP_PLUGIN_ID' in project '${project.path}'. " +
        "Apply it in that module's plugins block."
  }
  context.fold(false) { result, it ->
    result ||
        (it is CopyableThreadContextElement<*> && it.isActiveInThisCoroutineContextAndWorthCopying)
  }
}

fun valueBodiesBreakBeforeArguments() {
  require(x) {
    "A message that is much too long to stay on the same line as this call and its very short argument here"
  }
  val checked = checkNotNull(topmostRootView()) {
    "Stack top is inconsistent - no top view; stack=$viewStack, and more"
  }
  assertEquals(
    expected,
    transform(first) {
      "A value inside an argument, so the outer arguments break as they usually do, and the lambda stays"
    }
  )
  assertEquals(
    expected,
    items.map { value -> value.someVeryLongPropertyName.anotherVeryLongPropertyName.lastPropertyInTheChain }
  )
  require(
    enabled &&
        nothingElseIsRunning &&
        theQueueIsEmpty &&
        theConnectionIsOpen &&
        theSchemaIsCurrent &&
        ready
  ) {
    "Not ready"
  }
  check(
    tooLongToFitBecauseItsArgumentGoesOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOn(
      first,
      second
    )
  ) {
    "Not ready"
  }
  transform(
    first,
    second
  ) {
    "Two arguments, so they break with the body, however short they are and however long this is"
  }
}

fun infixCalls() {
  val database = mock<Database> {
    on { version } doReturn 1
  }
  contract {
    returns() implies value
  }
  val pairs = keys.map { key -> key to lookup(key) }
  val labels = keys.map { "label" to it }
}
