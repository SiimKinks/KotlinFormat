package a

@Table
data class OneEach(
  @Id val id: String,
  @Column(handleRecursively = false) val account: Account,
  val value: String
)

@Table
data class TwoOnOne(
  @Id
  @Column("_id")
  var id: Long? = null,
  @Column("stored_value")
  val value: String,
  val plain: Int
)

data class SingleParameter(@Id val value: Long)

data class TwoOnSingleParameter(
  @Id
  @Column(handleRecursively = false)
  val id: LeafId
)

data class BracketedPair(
  @get:[Rule Named("x")]
  val x: Int,
  @Id
  val id: Long
)

data class BracketedSingle(
  @get:[Rule] val x: Int,
  @Id val id: Long
)

data class BrokenArguments(
  @Id
  val id: Long? = null,
  val text: String,
  @Column(
    handleRecursively = false,
    onDeleteCascade = true
  )
  val entity: Entity
)

data class SingleBrokenArguments(
  @Column(
    handleRecursively = false,
    onDeleteCascade = true
  )
  val entity: Entity
)

data class TooWide(
  @Id
  val id: Long,
  val text: String,
  @Column(belongsToIndex = "relationship_lookup_by_account")
  val relationshipIdentifierOfTheAccou: RelationshipIdentifier
)

data class ExactlyFits(
  @Id val id: Long,
  @Column(belongsToIndex = "relationship_lookup_by_account") val relationshipIdentifierOfTheAcco: RelationshipIdentifier
)

data class ArgumentsTooWide(
  @Id
  val id: Long,
  @Supported(VeryLongFirstAnnotationArgument::class, VeryLongSecondAnnotationArgument::class, VeryLongThird::class)
  val x: Int
)

data class BlockDefault(
  @Id val id: Long,
  @Transient val block: () -> Unit = {
    println()
    println()
  }
)

class Commented(
  /** The first value. */
  @Id val id: Long,
  // The second value.
  @Column("b") val b: String, // after b
  /* inline */ @Column("c") val c: String
)

class CommentAfterAnnotation(
  @Id
  val id: Long,
  @Column("b")
  /* why */
  val b: String
)

class CommentTooWide(
  @Id
  val id: Long,
  /* second */ @Column(belongsToIndex = "relationship_lookup_by_account")
  val relationshipIdentifie: RelationshipIdentifier
)

class CommentOnFirst(
  /* A comment on the first parameter. */ @Id val id: Long,
  @Column(belongsToIndex = "relationship_lookup_by_account") val relationshipIdentifierOfTheAcco: RelationshipIdentifier
)

class DocumentedTooWide(
  /** The account's identifier. */
  @Column(belongsToIndex = "relationship_lookup_by_account")
  val relationshipIdentifierOfTheAccou: RelationshipIdentifier,
  @Id
  val id: Long
)

class LongCommentAfterAnnotation(
  @Id
  val id: Long,
  @Column(belongsToIndex = "relationship_lookup_by_account") // This comment is long enough to take its line past the limit ok.
  val account: Account
)

class CommentAfterTooWide(
  @Id
  val id: Long,
  @Column(belongsToIndex = "relationship_lookup_by_account")
  val legacyApiIdentifier: Long, // Kept for the old API, remove later.
  val name: String
)

class CommentsBeforeTooWide(
  @Id
  val id: Long,
  /** The account. */
  /* alias */ @Column(belongsToIndex = "relationship_lookup_by_account")
  val relationshipIdentifierOfTheAcco: RelationshipIdentifier
)

class CommentedPair(
  /** The first value. */
  @Id
  @Column("a")
  val id: Long, // after a
  /* inline */ @Column("c")
  val c: String,
  @Marker // why
  val d: Int
)

class Service @Inject constructor(
  @Named("a")
  @Cached
  private val first: First,
  @Named("b")
  second: Second
) {
  constructor(
    @Named("a")
    @Cached
    first: First
  ) : this(first, Second())

  fun one(
    @Named("a") first: First,
    vararg rest: Int
  ) {}

  fun two(
    @Named("a")
    @Cached
    first: First,
    @Named("b")
    second: Second,
    third: Int
  ) {}

  fun twoOnOne(
    @Named("a")
    @Cached
    first: First
  ) = first

  fun wide(
    @Named("a") first: First
  ): Observable<TransactionsForAccountAndPeriod> = first.observe()

  var value: Int = 0
    set(@A @B value) {
      field = value + 1
    }
}

val type: (@A @B x: Int, y: Int) -> Unit = { _, _ -> }

val anonymous = fun(
  @A
  @B
  x: Int,
  @C
  y: Int
) = x + y

class BlockCommentBeforeComma(
  @Column("legacy_api_identifier") val legacyApiIdentifier: Long /* old */
  // This column is kept for compatibility with the previous schema.
)

class CommentsAroundComma(
  @Id val id: Int,
  @Column("legacy_api_identifier") val legacyApiIdentifier: Long // old
  // This column is kept for compatibility with the previous schema.
)
