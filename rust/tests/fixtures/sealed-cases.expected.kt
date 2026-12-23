package a

sealed interface Dialog {
  data object Closed : Dialog

  data class EditList(
    val list: TodoList? = null
  ) : Dialog

  data class EditItem(
    val list: TodoList,
    val item: TodoItem? = null
  ) : Dialog

  class Plain(
    first: Int,
    second: Int
  ) : Dialog

  data class Helper(val value: Int)

  sealed class Nested(
    val code: Int
  ) : Dialog {
    class First(val name: String) : Nested(1)

    class Second(val name: String) : Nested(2)
  }
}

data class Outside(
  val list: TodoList
) : Dialog,
    Other

data class Unrelated(val list: TodoList) : Other

sealed class Inline {
  class A(val value: Int) : Inline()

  class B(val value: String) : Inline()
}

sealed class Wide {
  class A(
    val value: Int
  ) : Wide()

  class B(
    val aVeryLongParameterNameForThisCase: Map<String, List<SomeVeryLongTypeName>> = someDefaultValueForIt
  ) : Wide()
}

sealed class Result<out T> {
  class Success<T>(
    val value: T
  ) : Result<T>()

  class Failure(
    val error: Throwable,
    val retry: Boolean
  ) : Result<Nothing>()
}

class Screen {
  sealed class Event {
    class Click(
      val x: Int,
      val y: Int
    ) : Event()
  }

  class Scroll(
    val distance: Int
  ) : Screen.Event()
}

class Listener(val value: Int) : (Dialog) -> Unit {
  override fun invoke(dialog: Dialog) {}
}

class Tagged(
  val value: Int
) : @Tag Dialog

object Ui {
  sealed interface Action

  class Move(
    val x: Int,
    val y: Int
  ) : Action
}

class Back(
  val id: Int
) : Ui.Action

class Player {
  sealed class Event {
    class Play(val id: Long) : Event()
  }
}

open class Base {
  class A(val value: Int) : Base()

  class B(
    val value: Int,
    val other: Int
  ) : Base()
}
