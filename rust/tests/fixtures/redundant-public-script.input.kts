import java.io.File

public val root: File = File(".")

public fun list(): List<String> = root.list().orEmpty().toList()

public class Task public constructor(public val name: String)

public object Tasks {
  public val all: MutableList<Task> = mutableListOf()
}

public var counter: Int = 0
  public set
println(counter)

public var joined: Int = 0
  public set
++joined

public val braced: Int = 0
  public get
{ println(braced) }

public val getterFollowed: Int = 0
  public get
get()

public /* first */ val commented: Int = 1

println(list())
