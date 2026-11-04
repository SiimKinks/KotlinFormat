class Environment {
  val name: String = ""
  val isSubmodule get() = !submoduleName.isNullOrEmpty()
  val display: String get() = "$name#$id"

  val activeNames: List<String> get() = users
    .filter { it.active }
    .map(User::name)

  val summary
    get() = "Environment $name with ${submoduleDatabases.size} submodules and ${transformerElements.size} transformers"

  var counter: Int = 0
    private set

  var label: String = ""
    set(value) {
      field = value.trim()
    }

  var cached: Value? = null
    get() {
      val current = field ?: load()
      field = current
      return current
    }
    set(value) {
      field = value
      notifyChanged()
    }

  val items: List<String>
    field = mutableListOf()

  val lazyValue by lazy {
    compute()
  }
}
