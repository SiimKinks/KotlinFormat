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

class Empty() : First, Second

object Registry : FirstVeryLongInterfaceName,
    SecondVeryLongInterfaceName,
    ThirdVeryLongInterfaceName,
    FourthInterfaceName {
  fun register() {}
}
