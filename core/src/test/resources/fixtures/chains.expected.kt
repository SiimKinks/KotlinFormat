package com.example.chains

fun chains() {
  val title = repository
    .users
    .first()
    .name
    .orEmpty()
  val label = user
    ?.profile
    ?.displayName
    ?: "unknown"
  val short = user?.name ?: "unknown"
  val city = user.address.city.name
  val avatar = viewModel
    .state
    .value
    .selectedConversation
    .participants
    .first()
    .profile
    .avatarUrl
    ?: defaultAvatarUrlForUser
  val upper = name
    .trim()
    .uppercase()
  it.map { it.name }
    .toList()
  this.load()
    .cache()
  System
    .currentTimeMillis()
    .toString()
}

fun alignedArguments() {
  val user = findUserById(
    id = userId,
    includeDeleted = false
  )
  .toDomain()
  .validate()
  val single = findUserById(
    id = userId,
    includeDeleted = false
  )
  .toDomain()
  val plain = findUserById(
    id = userId,
    includeDeleted = false
  )
  val loaded = findUser(userId)
    .toDomain()
  findUserById(
    id = userId,
    includeDeleted = false
  )
  .toDomain()
  save(
    findUserById(
      id = userId,
      includeDeleted = false
    )
    .toDomain()
  )
  ids.map {
    findUserById(
      id = it,
      includeDeleted = false
    )
    .toDomain()
  }
  val mapped = findUserById(
    id = userId,
    includeDeleted = false
  )
  .toDomain()
  ?: fallback
  val asserted = findUserById(
    id = userId,
    includeDeleted = false
  )!!
  .toDomain()
  .validate()
  val indexed = findUsersByIds(
    ids = userIds,
    includeDeleted = false
  )[0]
  .toDomain()
  .validate()
  val wrapped = (findUserById(
    id = userId,
    includeDeleted = false
  ))
  .toDomain()
  .validate()
  val assertedSingle = findUserById(
    id = userId,
    includeDeleted = false
  )!!.toDomain()
  val loaded = findUser(userId)!!
    .toDomain()
    .validate()
}

fun elvis(): User {
  val found = findUser(userId) ?: return
  val user = findUserById(
    id = userId,
    includeDeleted = false
  )
  ?: return
  val name = repository
    .findUserById(
      id = userId,
      includeDeleted = false
    )
    ?: return
  val cached = cache
    .get(key)
    ?: database.load(
      key = key,
      fresh = true
    )
    ?: network.fetch(key)
    ?: throw IllegalStateException("missing")
  return findUserById(
    id = userId,
    includeDeleted = false
  )
  ?: fallback
}

fun assertions() {
  assertThat(
    cards
      .compile()
      .sql
  )
  .isEqualTo(
    """SELECT "summary_card"."author_summary.author.id", "summary_card"."author_summary.name" """ +
        """FROM "main"."summary_card""""
  )
}

fun callReceivers() {
  val names = listOf(first, second)
    .map(User::name)
  verify(disposable)
    .dispose()
  builder.addType(
    TableDaoWriter(table)
      .dao()
  )
  newSingleThreadContext("testSingleThreadContext").use {
    testBody(it)
  }
}

fun callReceiversInConditions(directory: File) = when {
  File(directory, ".git").exists() -> null
  isIgnored(directory) && !File(directory, ".git").isFile -> null
  else -> {
    if (File(directory, "build").exists()) clean()
    while (queue(name).isNotEmpty()) {
      step()
    }
    val found = File(directory, ".git")
      .exists()
    found
  }
}

fun wideCallReceivers() {
  val frozen = listOf(
    previous,
    shared,
    staged,
    stagedVersion,
    oldScript
  )
  .associateWith(File::readText)
  verify(it.presenter, never())
    .internalUnbindActions()
  fun walk(root: Any?): Set<Any> = walkRefs(root, false).keys

  val directories = listOf(
    "outer",
    "outer/plain/src",
    "outer/inner",
    "outer/inner/deep/src",
    "nested/a/b",
    "nested"
  )
  .associateWith {
    File(root, it)
  }
  val short = listOf("outer", "nested")
    .associateWith {
      File(root, it)
    }
  eventsForSelector(
    selectClass(CoroutinesTimeoutInheritanceTest.InheritedWithNoTimeout::class.java),
    capturedOut
  )
  .testTimedOut("usesBaseClassTimeout", 100)
  singleArgumentReceiverThatIsLong(selectClass(CoroutinesTimeoutInheritanceTest.InheritedWithNoTimeout::class.java))
    .testTimedOut("usesBaseClassTimeout", 100)
  val other = first +
      listOf("id", "key", "token")
        .flatMap { selected ->
          listOf(selected)
        }
}

fun linkCounts(source: File, directory: Directory, root: File) {
  sourceDirectory(
    source
      .absoluteFile
      .normalize()
      .parentFile
  )
  val name = Thread
    .currentThread()
    .name
  val output = directory
    .get()
    .asFile
  val columns = from
    .structure
    .columns
    .mapNotNull { it.lookupName }
  kotlinx
    .coroutines
    .guide
    .exampleCancel04
    .main()
  val paths = files.associate {
    it.relativeTo(root)
      .path to it.readText()
  }
  val path = File(root, "a").path
  val created = output.parentFile.mkdirs()
  if (!done.trySend(true).isSuccess) {
    error("failed to offer to done channel")
  }
  while (writer.get()?.state != TIMED_WAITING) {
    Thread.yield()
  }
}

fun elvisCount(alias: String?, declaration: Declaration) {
  val name = alias
    ?: declaration.name
    ?: ""
  val short = alias ?: ""
  val quoted = (alias ?: declaration.name)
    ?.let(::quote)
    ?: ""
  val direct = (alias ?: declaration.name)
    ?: ""
  val called = alias?.let(::quote) ?: ""
}
