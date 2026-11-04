class Holder {
  private val parser = Parser()
  private val buffer = ArrayList<Byte>()
  private val items = emptyList<String>()
  private val cache = mutableMapOf<String, Int>()
  private val names = mutableListOf<CharSequence>("a")
  private val typed = emptyList<String>()
  private val qualified = java.util.ArrayList<Int>()
  private var state: State = Idle()
  private val collection: Collection<String> = emptyList()
  private val repo: Repo = get()
  val publicParser: Parser = Parser()
}
