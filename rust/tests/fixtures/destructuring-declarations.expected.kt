fun destructuring() {
  val (a, b) = pair
  var (first, second) = listOf(1, 2)
  val (_, savedState) = stack.last()
  val (typed: Int, other: List<String>) = pair
  val (granted, notGranted) = permissions.partition { permission ->
    checkSelfPermission(application, permission) == GRANTED
  }
  val (valid, deferred) = resolver
    .getSymbolsWithAnnotation(VIEW_ANNOTATION)
    .partition { it.validateView(annotation) }
  val (blocking, observed) = try {
    compute()
  } catch (e: Exception) {
    fallback()
  }
  val (allTables, tables) = synchronized(this) { allTableRegistrations to tableRegistrations }
  @Suppress("UNUSED")
  val (x, y) = pair
  val (veryLongFirstEntryName, veryLongSecondEntryName) = someVeryLongFactoryFunctionNameThatGoesOnAndOn(argument)
  val (p, q) =
      @Suppress("A")
      compute()
  val (m, /* Between entries, so the declaration is copied. */ n) = pair
  val (s, t) = // After the equals sign.
      pair
  val (u, v) =
      "a string that is much too long to fit on this line because it just keeps going and going and going on and on"
  val (executed, awaited) = listOf(false, true)
    .map(case::run)
}
