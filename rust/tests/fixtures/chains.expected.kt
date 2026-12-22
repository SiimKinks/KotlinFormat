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
  )!!
  .toDomain()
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

fun elvisCalls(
  reader: Reader,
  rules: List<String>,
  queue: Queue,
  value: String
): Boolean {
  val line = reader.next() ?: break
  val hash = id?.hashCode() ?: 0
  val atLimit = names.first() ?: fallback
  val overLimit = names
    .first()
    ?: fallbacks
  val unknown = rules
    .firstOrNull { it !in ruleIds }
    ?: return rules
  val task = queue
    .removeFirstOrNull()
    ?: return false
  val worker = parkedWorkersStackPop() ?: return false
  val parsed = value
    .toLongOrNull()
    ?: error("unrecognized value")
  val view = dialog
    ?.findViewById(id)
    ?: view?.findViewById(id)
  val property = user.profile.displayName ?: "unknown user name"
  return true
}

fun elvisAfterPlainCall(
  state: State,
  cause: Throwable
): Boolean {
  val list = getOrPromoteCancellingList(state) ?: return false
  val token = tryResume(Unit, null, onCancellation) ?: return false
  val tokens = tryResume(Unit, null, onCancellation)
    ?: return false
  val retried = getOrPromoteCancellingList(state)
    ?: return COMPLETING_RETRY
  val handle = installParentHandle() ?: return false // fast path -- don't do anything without parent
  val either = cached()
    ?: loaded()
    ?: return false
  val alias = tag<TypeAliasTag>()
    ?.abbreviatedType
    ?: this
  add(
    getSubmoduleMetadata(submoduleDeclaration)
      ?: return null
  )
  add(find(id) ?: return null)
  if (state.isActive) {
    while (true) {
      val token = tryResume(Unit, null, onCancellation) ?: return false
    }
  }
  val copies = causes.map { tryCopyException(it) ?: it }
  val copied = causes.mapNotNull { cause ->
    tryCopyException(cause) ?: recoverFromStackFrame(cause)
  }
  return true
}

fun swing() = toStringInternalImpl() ?: "Swing"

override fun toString(): String = toStringInternalImpl()
  ?: "Swing.immediate"

val prev: Node get() = correctPrev() ?: findPrevious(_prev.value)

public actual val previousNode: Node
  get() = correctPrev() ?: findPrevNonRemoved(_prev.value)

fun elvisAfterCast(
  block: KtBlockExpression
): KtReturnExpression? {
  val returned = block
    .statements
    .singleOrNull() as? KtReturnExpression
    ?: return null
  val inner = statements
    .singleOrNull() as? KtIfExpression
    ?: return null
  val short = list.first() as T ?: x
  val view = finder(id) as V? ?: return null
  val longer = findViewWithIdentifier(identifier) as? DispatchedContinuation<Unit>
    ?: return null
  val property = declaration.bodyBlockExpression as? KtBlockExpression ?: return null
  val both = cache
    .get(key) as? Entry
    ?: database.load(key) as? Entry
    ?: return null
  return returned
}

fun elvisInParentheses(doc: Doc, node: ASTNode): Boolean {
  val long = node.treeParent?.elementType == KtNodeTypes.BLOCK &&
      (doc.flatWidth() ?: Int.MAX_VALUE) > SHORT_IF
  val width = (doc.flatWidth() ?: Int.MAX_VALUE) + indent
  val name = (findDeclaration(node) ?: return false).name
  val twoCalls = (
    Doc.Concat(listOf(plainReceiver) + links)
      .flatWidth()
      ?: Int.MAX_VALUE
  ) <= VERY_SHORT
  val twoFallbacks = (
    doc.flatWidth()
      ?: other.flatWidth()
      ?: Int.MAX_VALUE
  ) > SHORT_IF
  return long
}

fun veryShortChains(file: File, router: Router) {
  val rules = list().toSet()
  val atLimit = verify(router).onDetach()
  val overLimit = verify(routers)
    .onDetach()
  val property = list()
    .toSet()
    .size
  val configs = Configs()
    .configIn(workingDirectory)
  val existing = names.filter {
    File(it).exists()
  }
  verify(mock).dispose()
  assertThat(open().isFormatted(A))
  assertEquals(
    0,
    flowOf<Int>().count()
  )
  listOf(
    known,
    open().isFormatted(A),
    open().isFormatted(B)
  )
  render(
    title = name,
    exists = File(name).exists()
  )
  if (File(name).exists()) return
}
