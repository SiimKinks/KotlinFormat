fun keptSemicolons(y: Int) {
  val x = when (y) {
    1 -> a;
    else -> b
  }
  when (y) {
    1 -> a; // after
    else -> b;
  }
  when (y) {
    1 -> {
      a();
      b()
    };
    2 -> c;
    else -> d
  }
  when {
    a -> x();
    { f } -> t
  }
  when (y) { 1 -> a /* note */; else -> b }
}
