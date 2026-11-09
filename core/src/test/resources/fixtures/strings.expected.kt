class Examples {
  val spacing = "x ${left + right} y"
  val value = "Empty{${if (isActive) "Active" else "New"}}"
  val calls = "${items.joinToString { it.name }} and ${a.b(c = 1, d = 2)}"
  val action = "${items.map { log(it) }}"
  val nested = "${"inner ${left + right}"}"
  val character = "ToStringTest${'$'}launchHierarchy"

  val spaces = text
    .trim { it <= ' ' }
    .split(' ', '\t')

  val broken = "Constructor-backed $modelKind models: ${diagnosticPath(inherited.name)}"

  val overflow =
      "Found references to atomicfu in jar file $name in the following class files: ${foundClasses.joinToString("") { "\n\t\t" + it }}"

  val raw = """
      first ${left + right} line
        second $name
      @Database(${databaseArguments(name = name, version = version)})
      """.trimIndent()

  val multiDollar = $$"""
    $${kotlinLiteral(id)} and $name and ${ name }
  """

  val multiDollarOneLine = $$"$${left + right}"

  val names = "$name and $name and $this"
  val following = "$name.path $name, $name$other $name"
  val joined = "${name}s ${name}_x ${name}1 Per${prefix}Node"
  val notNames = "${a.b} ${this@Examples} ${`a b`} ${f()}"
  val multiDollarName = $$"$$name and ${name}"

  val templateBlock = "${
    when (a) {
      1 -> "one"
      else -> "other"
    }
  }"

  val chain = "${authorIdsOf(authors).asScalar()} at ${SimpleDateFormat("yyyyMMdd").format(Date())}"

  val statements = "Unexpected ${
    items.forEach {
      log(it)
      count++
    }
  }, last ${
    actionIndex.value.let {
      when {
        it < 0 -> "finished"
        else -> "action $it"
      }
    }
  }"

  val rawStatements = """
    first ${
      items.forEach {
        log(it)
        count++
      }
    }
      second ${
        items.forEach {
          log(it)
          count++
        }
      } end
    """.trimIndent()

  val commented = "${/* Kept. */ name}"
}
