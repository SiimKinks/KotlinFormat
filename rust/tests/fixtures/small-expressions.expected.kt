@Suppress("unused", "DEPRECATION")
@Deprecated(
  level = DeprecationLevel.HIDDEN,
  message = "Since 1.2.0, binary compatibility with versions <= 1.1.x and older"
)
class Foo @Inject constructor(@param:Named("id") val id: Long) : Base(id), List<String> by emptyList() {
  @field:JvmField
  val type = Foo::class

  val javaType = Foo::class.java
  val print = ::println
  val length = String?::length
  val negated = - -x
  val positive = + +x
  val parenthesized = -(-x)
  val doubleNegated = !!(a == b)
  val notNot = !!flag
  val notAsserted = !x!!
  val inverted = !flag
  val asserted = x!!
  val element = matrix[1, 2]
  val cast = x as String?
  val check = x !is Int
  val safeCast = x as? List<*>

  val name = JavaDirectoryService
    .getInstance()
    .getPackage(defaultDirectory)!!
    .qualifiedName

  fun f() {
    i++
    --j
    val names = items.map(Item::name)
  }
}

@Module(
  includes = [ProductsBindingsModule::class, UserModule::class, SomeOtherModule::class],
  subcomponents = [ProductScanComp::class, ProductEditComp::class, ProductDetailsComp::class]
)
class Modules

class NewNodeAction : NodeAction(
  title = "Node",
  description = "Creates new node skeleton structure",
  icon = AllIcons.Nodes.Project
) {
  fun run() = Unit
}

abstract class NodeFlow<
  RootNode : FlowableNode,
  Input : FlowInput,
  EndNode : FlowableNode
> : (RootNode, Input) -> FlowStep<EndNode> {
  abstract override fun invoke(root: RootNode, input: Input): FlowStep<EndNode>
}

val adapter: EntityDefaultIdentityAdapter<TestEntity> = object : EntityDefaultIdentityAdapter<TestEntity>() {
  override fun id() = 1

  override fun name() = "entity"
}

class T {
  val adapter: EntityDefaultIdentityAdapter<TestEntity> = object :
      EntityDefaultIdentityAdapter<TestEntity> by TestAdapter(),
      EntityGeneratedIdAdapter<TestEntity> {
    override fun assignGeneratedId(entity: TestEntity, rowId: Long) {
      entity.generatedRowId = rowId
    }
  }

  val short = object : Runnable {
    override fun run() = Unit
  }
}

@Warmup(
  iterations = 5,
  time = 1,
  timeUnit = TimeUnit.SECONDS
)
@Index(value = "lookup")
class B
