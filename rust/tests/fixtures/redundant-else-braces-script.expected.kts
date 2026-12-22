val ready = System.getenv("READY") != null
val cached = System.getenv("CACHED") != null

when {
  ready -> if (cached) load() else if (ready) fetch()
  else -> skip()
}

when {
  ready && cached -> 0
  else -> if (cached) {
    1
  } else {
    if (ready) 2
  }
}
