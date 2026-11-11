class Repository(
  private val database: Database,
  private val cache: Cache
) : BaseRepository(database),
    Closeable,
    Flushable {
  fun flush() {}
}

class Single(
  private val database: Database,
  private val cache: Cache
) : BaseRepository(database)

class Small(val id: Long) : Base(id), Closeable

class Plain(
  id: Long
) : FirstVeryLongInterfaceName(id),
    SecondVeryLongInterfaceName,
    ThirdVeryLongInterfaceName,
    FourthInterface

expect class Empty() : First, Second

object Registry : FirstVeryLongInterfaceName,
    SecondVeryLongInterfaceName,
    ThirdVeryLongInterfaceName,
    FourthInterfaceName {
  fun register() {}
}

internal abstract class Segment<S : Segment<S>>(id: Long, prev: S?) : ConcurrentLinkedListNode<S>(prev),
    // Segments store waiting continuations, so they implement this marker interface.
    NotCompleted {
  fun f() {}
}

class Commented(x: Int) : First(), // Same line.
    Second,
    /* Inline. */ Third

public abstract class TestDispatcher internal constructor() : CoroutineDispatcher(),
    Delay,
    DelayWithTimeoutDiagnostics {
  public abstract val scheduler: TestCoroutineScheduler
}

expect class Empty() : Base(), Closeable
