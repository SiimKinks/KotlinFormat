class Repository(
  private val database: Database,
  private val cache: Cache
) : BaseRepository(database),
    Closeable,
    Flushable {
  fun flush() {}
}

class Single(
  private val database: Database,
  private val cache: Cache
) : BaseRepository(database)

class Small(val id: Long) : Base(id), Closeable

class Plain(
  id: Long
) : FirstVeryLongInterfaceName(id),
    SecondVeryLongInterfaceName,
    ThirdVeryLongInterfaceName,
    FourthInterface

expect class Empty() : First, Second

object Registry : FirstVeryLongInterfaceName,
    SecondVeryLongInterfaceName,
    ThirdVeryLongInterfaceName,
    FourthInterfaceName {
  fun register() {}
}

internal abstract class Segment<S : Segment<S>>(id: Long, prev: S?) : ConcurrentLinkedListNode<S>(prev),
    // Segments store waiting continuations, so they implement this marker interface.
    NotCompleted {
  fun f() {}
}

class Commented(x: Int) : First(), // Same line.
    Second,
    /* Inline. */ Third

public abstract class TestDispatcher internal constructor() : CoroutineDispatcher(),
    Delay,
    DelayWithTimeoutDiagnostics {
  public abstract val scheduler: TestCoroutineScheduler
}

expect class Empty() : Base(), Closeable

class Box<T>(
  val first: T,
  val second: T
) where T : Comparable<T>,
        T : CharSequence {
  fun x() {}
}

class Boxes<T>(
  val first: T,
  val second: T
) : Base(first),
    Closeable
    where T : Comparable<T>,
          T : CharSequence

class SmallBox<T>(first: T, second: T) : Base(first) where T : Comparable<T>, T : CharSequence

class SingleBox<T>(
  val first: T,
  val second: T
) where T : Comparable<T> {
  fun x() {}
}

class BoxesWithBody<T>(
  val first: T,
  val second: T
) : Base(first),
    Closeable
    where T : Comparable<T>,
          T : CharSequence {
  fun x() {}
}

class Triple<T>(
  val first: T,
  val second: T
) : Base(first),
    Closeable,
    java.io.Serializable
    where T : Comparable<T>,
          T : CharSequence,
          T : Appendable

class OneConstraint<T>(
  val first: T,
  val second: T
) : Base(first),
    Closeable
    where T : Comparable<T> {
  fun x() {}
}

class OneSupertype<T>(
  val first: T,
  val second: T
) : Base(first) where T : Comparable<T>,
                      T : CharSequence {
  fun x() {}
}

class Unbroken<T>(first: T) : Base(first), Closeable where T : Comparable<T>, T : CharSequence

class NoConstructor<T> : FirstVeryLongInterfaceName<T>,
    SecondVeryLongInterfaceName,
    ThirdVeryLongInterfaceName,
    FourthInterfaceName
    where T : Comparable<T>,
          T : CharSequence {
  fun register() {}
}

interface Registry<T> : FirstVeryLongInterfaceName<T>,
    SecondVeryLongInterfaceName,
    ThirdVeryLongInterfaceName,
    FourthInterfaceName
    where T : Comparable<T>,
          T : CharSequence {
  fun register()
}

class CommentedBox<T>(first: T) : Base(first), // Same line.
    Closeable
    where T : Comparable<T>, // Ordered.
          T : CharSequence {
  fun x() {}
}

class Cache<T> : BaseCache<T>(
  name = "accounts",
  capacity = 1024
) where T : Comparable<T>,
        T : CharSequence {
  fun x() {}
}

class SingleCache<T> : BaseCache<T>(
  name = "accounts",
  capacity = 1024
) where T : Comparable<T> {
  fun x() {}
}

class FlatCache<T> : BaseCache<T>(1024) where T : Comparable<T>, T : CharSequence {
  fun x() {}
}

class ConstructorCache<T>(first: T) : BaseCache<T>(
  name = "accounts",
  capacity = 1024
) where T : Comparable<T>,
        T : CharSequence {
  fun x() {}
}

class BrokenCache<T>(
  val first: T,
  val second: T
) : BaseCache<T>(
  name = "accounts",
  capacity = 1024
) where T : Comparable<T>,
        T : CharSequence {
  fun x() {}
}

class ClosingCache<T>(first: T) : BaseCache<T>(
  name = "accounts",
  capacity = 1024
), Closeable where T : Comparable<T>,
                   T : CharSequence {
  fun x() {}
}

class LambdaCache<T> : BaseCache<T>(
  {
    println("a")
    println("b")
  }
) where T : Comparable<T>,
        T : CharSequence

class Evicts<T> : BaseCache<T>(nameOfTheCacheForAccounts, capacityOfTheCacheForAccounts, evictionPolicyOfTheCache, more)
    where T : Comparable<T>,
          T : CharSequence {
  fun x() {}
}

class TypeParameters<
  TFirstVeryLongTypeParameterName,
  TSecondVeryLongTypeParameterName,
  TThirdVeryLongTypeParameterName
> : Base where TFirstVeryLongTypeParameterName : Comparable<TFirstVeryLongTypeParameterName>,
               TThirdVeryLongTypeParameterName : CharSequence {
  fun x() {}
}

interface TypeParameterRegistry<
  TFirstVeryLongTypeParameterName,
  TSecondVeryLongTypeParameterName,
  TThirdVeryLongTypeParameterName
> where TFirstVeryLongTypeParameterName : Comparable<TFirstVeryLongTypeParameterName>,
        TThirdVeryLongTypeParameterName : CharSequence {
  fun register()
}

class SingleTypeParameterConstraint<
  TFirstVeryLongTypeParameterName,
  TSecondVeryLongTypeParameterName,
  TThirdVeryLongTypeParameterName
> : Base where TFirstVeryLongTypeParameterName : Comparable<TFirstVeryLongTypeParameterName> {
  fun x() {}
}

class InjectedCache<T> @Inject(
  firstVeryLongArgumentName = 1,
  secondVeryLongArgumentName = 2,
  third = 3
) constructor(first: T) : Base where T : Comparable<T>,
                                     T : CharSequence {
  fun x() {}
}

class DelegatedCache<T>(first: T) : Cache<T> by createCache(
  firstVeryLongArgumentName,
  secondVeryLongArgumentName,
  third
), Closeable where T : Comparable<T>,
                   T : CharSequence {
  fun x() {}
}

@Suppress("UNCHECKED_CAST")
class AnnotatedBox<T>(first: T) : Base(first) where T : Comparable<T>, T : CharSequence {
  fun x() {}
}

class LongConstraint<T, TFirstVeryLongTypeParameterName>(
  val identifier: T,
  val forceRefresh: Boolean
) : Base(identifier)
    where T : Any,
          TFirstVeryLongTypeParameterName : Collection<TThirdVeryLongTypeParameterNameLongerAndLonger> {
  fun x() {}
}

class LongTypeParameterConstraint<
  TFirstVeryLongTypeParameterName,
  TSecondVeryLongTypeParameterName,
  TThirdVeryLongTypeParameterName
> : Base
    where TFirstVeryLongTypeParameterName : Comparable<TFirstVeryLongTypeParameterName>,
          TThirdVeryLongTypeParameterName : Comparable<TThirdVeryLongTypeParameterNameLongerAndLongerAndLonger1234> {
  fun x() {}
}

class LongConstraintAfterParameters<T, TFirstVeryLongTypeParameterName>(
  val identifier: T,
  val forceRefresh: Boolean,
  val timeoutMillis: Long
) where T : Any,
        TFirstVeryLongTypeParameterName : Collection<
          TThirdVeryLongTypeParameterNameLongerAndLongerAndLongerAndLonger1
        > {
  fun x() {}
}

class LongConstraintCache<T>(first: T) : BaseCache<T>(
  name = "accounts",
  capacity = 1024
), Closeable
    where T : Comparable<T>,
          T : Collection<TThirdVeryLongTypeParameterNameLongerAndLongerAndLongerAndLongerAndLongerAndLongerAnd1> {
  fun x() {}
}

class GenericSupertypeArguments(
  context: ActionOnSaveContext
) : ActionOnSaveBackedByOwnConfigurable<KotlinformatConfigurable>(
  context,
  CONFIGURABLE_ID,
  KotlinformatConfigurable::class.java
) {
  fun x() {}
}

class GenericSupertypeWithoutParameters : ActionOnSaveBackedByOwnConfigurable<KotlinformatConfigurable>(
  defaultContext,
  CONFIGURABLE_ID,
  KotlinformatConfigurable::class.java
) {
  fun x() {}
}

class GenericSupertypeOneArgument(
  context: ActionOnSaveContext
) : ActionOnSaveBackedByOwnConfigurable<KotlinformatConfigurable>(
  KotlinformatConfigurableThatIsLongEnoughToOverflow::class.java
) {
  fun x() {}
}

class GenericSupertypes(
  context: ActionOnSaveContext
) : ActionOnSaveBackedByOwnConfigurable<KotlinformatConfigurable>(
  context,
  CONFIGURABLE_ID,
  KotlinformatConfigurable::class.java
),
    Closeable,
    Flushable {
  fun x() {}
}

class WideSupertypeTypeArguments : ActionOnSaveBackedByOwnConfigurable<
  KotlinformatConfigurableWithAVeryLongName,
  AnotherConfigurableWithAVeryLongName,
  Third
>(context) {
  fun x() {}
}

class GenericSupertypeNoArguments(
  context: ActionOnSaveContext
) : ActionOnSaveBackedByOwnConfigurable<KotlinformatConfigurable, AnotherConfigurableWithAVeryLongName, Third>() {
  fun x() {}
}

val genericLiteral = object :
    ActionOnSaveBackedByOwnConfigurable<KotlinformatConfigurable>(
      context,
      CONFIGURABLE_ID,
      KotlinformatConfigurable::class.java
    ) {
  fun x() {}
}
