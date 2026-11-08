class Examples : Base(), First<Int>, Second<Int, String> {
  override fun plain() = super.plain()

  override val property get() = super.property

  override fun qualified() = super<First>.qualified()

  override fun spaced() = super<First>.spaced()

  override fun generic() = super<Second<Int, String>>.generic()

  override fun multiline() = super<First>.multiline()

  override fun commented() = super /* Kept. */ <First>.commented()

  inner class Inner : Base() {
    override fun labeled() = super@Examples.labeled()

    override fun both() = super<First>@Examples.both()
  }

  override fun operand() = super.operand() + other.toString()

  override fun chain() = super
    .chain()
    .map { it.name }
    .first()

  override fun statements() {
    super.statements()
    super.onSend.register(this, select, element)
    super
      .chain()
      .first()
  }
}
