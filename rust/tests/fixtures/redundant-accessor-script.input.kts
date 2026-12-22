var count = 0
  get() = field
  set(value) { field = value }
val next = 2

var guarded = 0
  private set(value) { field = value }
println(guarded)

var getterFollowed = 0
  get() = field
get()

var lambdaFollowed = 0
  set(value) { field = value }
{ println() }

var annotationFollowed = 0
  set(value) { field = value }
@Marker set(4)

var incrementFollowed = 0
  set(value) { field = value }
++incrementFollowed

var parenthesized = 0
  get() = field
(parenthesized)

var typed: Int = 0
  set(value: Int) { field = value + 1 }

var bodyless = 0
  set
println(bodyless)

var bodylessFollowed = 0
  set
{ println() }

val bodylessGetter = 0
  get
get()

var bodylessIncrement = 0
  set
++bodylessIncrement
