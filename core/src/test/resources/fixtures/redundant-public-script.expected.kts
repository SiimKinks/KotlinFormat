import java.io.File

val root = File(".")

fun list(): List<String> = root
  .list()
  .orEmpty()
  .toList()

class Task(val name: String)

object Tasks {
  val all = mutableListOf<Task>()
}

var counter = 0

println(counter)

var joined = 0
  public set

++joined

val braced = 0
  public get

{
  println(braced)
}

val getterFollowed = 0
  public get

get()

/* first */
val commented = 1

println(list())
