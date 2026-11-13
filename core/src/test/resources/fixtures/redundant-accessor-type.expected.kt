package fixtures

typealias Count = Int
typealias Handler = (String) -> Unit

class Settings<T>(initial: T) {
  var limit: Int = 0
    set(value) {
      field = value.coerceAtLeast(0)
    }

  var total = 0L
    set(value) {
      field = value + 1
    }

  var current: T = initial
    set(newValue) {
      field = newValue
      notifyChanged()
    }

  var name: String? = null
    set(value) {
      field = value?.trim()
    }

  var aliased: Count = 0
    set(value) {
      field = value + 3
    }

  var handler: Handler = {}
    set(value) {
      field = value
      notifyChanged()
    }

  var marked: @Marker Int = 0
    set(value) {
      field = value + 1
    }

  var annotatedParameter: Int = 0
    set(@Marker value) {
      field = value + 1
    }

  val size: Int get() = 3

  val sum: Int
    get() {
      val base = 3
      return base + 4
    }

  var offset: Int = 0
    get() = field + 1
    set(value) {
      field = value - 1
    }

  private val max get() = 10
  private val min get() = 0

  private val cached = 3
    get() = field + 1

  var unknownAnnotations: Int = 0
    set(value: @Marker Int) {
      field = value + 1
    }

  var annotatedProperty: @Marker Int = 0
    set(value: Int) {
      field = value + 1
    }

  var function: Handler = {}
    set(value: (String) -> Unit) {
      field = value
      notifyChanged()
    }

  val untyped get(): Int = 3
  private val untypedPrivate get(): Int = 10
  val differs: Int get(): Count = 3
  val qualified: Int get(): kotlin.Int = 3

  val commented: Int
    get(): /* exact */ Int = 3

  var commentedSetter: Int = 0
    set(value: /* exact */ Int) {
      field = value + 1
    }
}

var <T> MutableList<T>.head: T
  get() = first()
  set(value) {
    this[0] = value
  }
