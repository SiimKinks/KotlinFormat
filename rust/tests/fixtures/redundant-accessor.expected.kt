package fixtures

class Counter {
  var count = 0
  var total = 0
  var limit = 0
  var renamed = 0
  var both = 0
  var typed: Int = 0

  var guarded = 0
    private set

  var internalSetter = 0
    internal set

  private var hidden = 0

  var injected = 0
    @Inject
    set

  var named = 0
    @JvmName("readNamed")
    get

  var annotatedPrivate = 0
    @Inject
    private set

  var computed = 0
    get() = field + 1

  var observed = 0
    set(value) {
      field = value
      notifyChanged()
    }

  val constant: Any = "x"
    get() = field

  val block: Any = "x"
    get() = field

  var uninitialized: Int
    set(value) {
      field = value
    }

  var getterTyped = 0
    get(): Int = field

  var annotatedParameter = 0
    set(@Marker value) {
      field = value
    }

  var shadowed = 0
    set(field) {
      field = field
    }

  var escaped = 0
    set(value) {
      `field` = value
    }

  var added = 0
    set(value) {
      field += value
    }

  var other = 0
    set(value) {
      field = other
    }

  var qualified = 0
    set(value) {
      this.field = value
    }

  var labeled = 0
    get() {
      return@get field
    }

  @JvmField
  var exposed = 0
    get() = field

  var commentedGetter = 0
    get() = /* raw */ field

  var commentedSetter = 0
    set(value) {
      // stored as is
      field = value
    }

  var commentedBetween = 0
    get() = field
    // about the setter
    set(value) {
      field = value + 1
    }

  var commentedModifier = 0
    @Inject
    set(value) /* plain */ {
      field = value
    }

  init {
    uninitialized = 0
  }
}

open class Base {
  open val label: Any = "base"
  override val name: String = "base"

  final override val id: Any = 1
    get() = field

  private val secret: Any = 1
    get() = field
}

class Final {
  open val label: Any = "final"
    get() = field
}

interface Source {
  var value: Int
    get() = field
    set(value) {
      field = value
    }
}

object Registry {
  var size = 0
}

val Int.doubled: Int get() = field

var top = 0

class Bodyless {
  var count = 0
  val size = 0
  var both = 0
  lateinit var name: String
  val constant: Any = "x"
  var uninitialized: Int
  open val label = "x"
  var getterFirst = 0

  var guarded = 0
    private set

  var injected = 0
    @Inject
    set

  val inlined: Int
    inline get

  val external: Int
    external get

  var commented = 0
    /* keep */
    set

  var trailing = 0 // about the setter
    set

  @JvmField
  val exposed = 0
    get

  val items: List<String>
    field = mutableListOf()
    get

  val readOnly = 0
    set

  init {
    uninitialized = 0
  }
}

object BodylessConstants {
  const val LIMIT = 1
    get
}

interface BodylessSource {
  val value: Int
  var mutable: Int
}

abstract class BodylessBase {
  abstract val value: Int
}

val String.bodylessExtension: Int

val bodylessDelegated by lazy { 1 }

var bodylessTop = 0
