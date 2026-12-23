class Examples {
  val leftEdge = """
plugins {
  alias(libs.plugins.android.library)
}
""".trimIndent()

  val deep = """
              first

                nested
              last
    """.trimIndent()

  val margin = """
        |Does not start with expected lines
            |=== Actual result:
      |$result and ${result.size}
    """.trimMargin()

  val chained = """
          a
          b
  """.trimIndent().lines()

  fun call() {
    error(
      """
    Unexpected value
      in name
    """.trimIndent()
    )
  }

  val withTemplate = """
      value $name
    """.trimIndent()

  val textOnQuoteLine = """first
      second
    """.trimIndent()

  val marginWithoutBar = """
        |first
        second
    """.trimMargin()

  val indentedBlankLine = """
      first
        
      second
    """.trimIndent()

  val trailingSpaces = """
      first 
        second
    """.trimIndent()

  val untrimmed = """
      first
    """

  val tabs = """
	first
	""".trimIndent()

  val customMargin = """
        >first
    """.trimMargin(">")
}
