class Parameter(
  val identity: Identity,
  val encoding: Encoding
) {
  internal constructor(name: String, encoding: ParameterEncoding<W, R, N, T>) : this(
    identity = ParameterIdentity(
      name = name,
      encode = encoding.encode
    ),
    encoding = encoding
  )

  constructor(name: String) : this(
    identity = Identity(name),
    encoding = Encoding.Default
  )

  constructor(
    testTimeoutMs: Long,
    cancelOnTimeout: Boolean,
    enableCoroutineCreationStackTraces: Boolean
  ) : this(testTimeoutMs, cancelOnTimeout, enableCoroutineCreationStackTraces, true)

  constructor(
    testTimeoutMs: Long,
    cancelOnTimeout: Boolean = false
  ) : this(testTimeoutMs, cancelOnTimeout, true)

  constructor(a: Int) : this(a, aVeryLongArgumentExpressionThatGoesOnAndOn, anotherVeryLongArgumentExpression, third)

  constructor(
    a: Long
  ) : this(a, aVeryLongArgumentExpressionThatGoesOnAndOn, anotherVeryLongArgumentExpression, thirdArgument)

  constructor(
    a: Short
  ) : this(
    a,
    aVeryLongArgumentExpressionThatGoesOnAndOn,
    anotherVeryLongArgumentExpression,
    thirdArgument,
    fourthArgument
  )

  constructor() : this(0, NonBlockingContext)

  constructor(delegate: Dispatcher) : this({ delegate })

  constructor(index: Int) : this() {
    indexInArray = index
  }

  constructor(b: Long) : this(
    b, // Trailing comment.
    1
  )

  constructor(c: Char) : /* Before the call. */ this(c)
}

class Failure : RuntimeException {
  constructor(message: String) : super(message)

  constructor(message: String, cause: Throwable?) : super(message, cause)
}

class Commented : /* Before the supertypes. */ Base()
