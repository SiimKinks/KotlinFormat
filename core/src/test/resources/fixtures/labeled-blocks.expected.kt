fun labeledBlocks(a: Boolean, items: List<Int>) {
  while (a) body@{ act() }
  do body@{ act() } while (a)
  for (item in items) @Suppress("unused") { act() }
  while (a) @Suppress("unused") body@{ act() }
  if (a) body@{ act() }
  if (a) @Suppress("unused") { act() } else { other() }
  if (a) body@{ act("a rather long argument that fills the line", "and another long argument that overflows it") }
  while (a) {
    inner@ for (item in items) {
      act()
    }
  }
  while (a) {
    act() argument@{
      other()
    }
  }
  if (a) throw @Suppress("unused") failure()
}
