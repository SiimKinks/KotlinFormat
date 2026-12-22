import com.example.collections.emptyList

class Parser {
  companion object {
    operator fun invoke(): Parser = create()
  }
}

private val items: List<String> = emptyList()
private val parser: Parser = Parser()

fun buffer(): ArrayList<Byte> = TODO()

fun ArrayList(): ArrayList<Byte> = buffer()

private val bytes: ArrayList<Byte> = ArrayList()
