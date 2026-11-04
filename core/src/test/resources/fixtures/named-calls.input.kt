class Holder {
  private val parser: Parser = Parser()
  private val buffer: ArrayList<Byte> = ArrayList()
  private val items: List<String> = emptyList()
  private val cache: MutableMap<String, Int> = mutableMapOf()
  private val names: MutableList<CharSequence> = mutableListOf("a")
  private val typed: List<String> = emptyList<String>()
  private val qualified: java.util.ArrayList<Int> = java.util.ArrayList()
  private var state: State = Idle()
  private val collection: Collection<String> = emptyList()
  private val repo: Repo = get()
  val publicParser: Parser = Parser()
}
