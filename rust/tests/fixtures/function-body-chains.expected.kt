class Repository {
  fun loadUserProfile(
    id: Long,
    force: Boolean,
    scope: CoroutineScope
  ): Result = repository.load(id, force, scope, defaultTimeoutMillis)

  fun loadUserProfileFromNetwork(
    id: Long,
    force: Boolean,
    scope: CoroutineScope
  ): Flow<Result> = Companion.default.load(id)

  fun configuredTimeoutMillis(
    configuration: Configuration,
    fallback: Long
  ): Long = Companion.defaultConfiguration.timeouts.network.timeoutMillis

  override fun <T : Any> publishMessage(
    message: T
  ): Observable<NearbyMessage<T>> = getMessagesClient()
    .flatMapObservable { client ->
      client.publish(message)
      client.subscribe(listener)
    }

  override fun <T : Any> subscribeToMessages(
    type: Class<T>
  ): Observable<NearbyMessage<T>> = getMessagesClient().flatMap { client ->
    client.subscribe(type)
    client.messages(type)
  }

  fun <P> deferred(
    builder: EntityUpdateByColumnBuilder<P>,
    byColumn: Unique<P>
  ) = (builder as UpdateByColumnBuilder<P>).deferred(byColumn)

  fun networkTimeoutMillisForConfiguration(
    configuration: Configuration
  ): Long = Companion.defaultConfiguration.timeouts.network.timeoutMillis

  fun provideSharedPreferences(
    context: Application
  ): SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

  fun loadUserProfile(identifier: Long, forceRefresh: Boolean) = (
    primaryRepository
      ?: secondaryRepository
      ?: fallbackRepository
  )
  .load(identifier)

  fun f(a: Int, b: Int) = repository
    .someEvenLongerFunctionNameThatOverflowsTheLineByQuiteABitMoreThanBeforeAndAgainAndMore(
      a,
      b
    )

  fun loadUserProfileFromNetworkWithAVeryLongName(): Flow<Result> = Companion.defaultRepository.load(
    identifier,
    forceRefresh
  )
}

class WrappedBodies {
  fun <T> describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean
  ): T = repository.loadProfile(identifier, forceRefresh) as T

  fun <T> describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean
  ): T? = repository.loadProfile(identifier, forceRefresh) as? T

  fun describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean
  ): Profile = repository
    .loadProfile(identifier)
    .withRefresh(forceRefresh)
    .single()!!

  fun describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean
  ): Profile = repository.profiles.cached.byIdentifier.loaded!!

  fun <T> promiseAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean
  ): T = GlobalScope.promise {
    repository.loadProfile(identifier, forceRefresh)
  } as T

  fun <T> short(identifier: Long): T = repository.loadProfile(identifier, forceRefresh, timeoutMillis, scope) as T

  fun <T> describeAccountStateForUsersWithoutAnyParametersAtAll(): T =
      repository.loadProfile(identifier, forceRefresh) as T

  fun describe(identifier: Long, force: Boolean): Profile =
      (repository.loadProfileFromTheNetworkOrTheLocalCache(identifier) as Profile)!!
}

class BraceReceivers {
  fun describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ) = when (identifier) {
    1L -> "one"
    else -> "other"
  }
  .let { it + forceRefresh }
  .toString()

  fun describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ) = when (identifier) {
    1L -> "one"
    else -> "other"
  }
  .toString()

  fun describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ) = try {
    load(identifier)
  } catch (e: Exception) {
    null
  }
  .toString()

  fun describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ) = if (forceRefresh) {
    load(identifier)
  } else {
    null
  }
  .toString()

  fun describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ) = object : Foo {
    override fun bar() = 1
  }
  .also {
    register(it)
  }

  fun describeAccountStateForUsers(
    identifier: Long,
    forceRefresh: Boolean,
    timeoutMillis: Long
  ) = flow {
    emit(identifier)
  }
  .map { it + 1 }
  .toList()

  fun describeState(identifier: Long, refresh: Boolean) = flow {
    emit(identifierWithAVeryLongName)
  }
  .map { it + 1 }
  .toList()

  fun describeState(
    identifier: Long,
    refresh: Boolean
  ) = when (identifier) {
    1L -> "one"
    else -> "other"
  }
  .let { it + refresh }
  .toString()

  fun short(identifier: Long) = when (identifier) {
    1L -> "one"
    else -> "other"
  }
  .let { it + refresh }
  .toString()
}
