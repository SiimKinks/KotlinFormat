package a

fun itemsFor(listId: Long) = (
  SELECT
      FROM TODO_ITEM
      WHERE (TODO_ITEM.LIST IS listId)
      ORDER_BY arrayOf(TODO_ITEM.COMPLETED.ASC(), TODO_ITEM.TITLE.ASC())
)

fun find(id: Long) = (
  SELECT
      FROM TODO_LIST
      WHERE (TODO_LIST.ID IS id)
)

val authors: List<Author> = (
  SELECT
      FROM AUTHOR
      WHERE ((AUTHOR.FIRST_NAME LIKE "Foo%") AND (AUTHOR.LAST_NAME IS_NOT "Bar"))
      ORDER_BY AUTHOR.LAST_NAME.DESC()
      LIMIT 10
)
.execute()

fun queries() {
  val without = (
    DELETE
        FROM BOOK
        WHERE (
          BOOK.AUTHOR IN (
            SELECT
                COLUMN AUTHOR.ID
                FROM AUTHOR
                WHERE AUTHOR.PUBLISHER.IS_NULL()
          )
        )
  )
  val short = SELECT COLUMN BOOK.ID FROM BOOK
  val shortReceiver = (
    SELECT
        COLUMN BOOK.ID
        FROM BOOK
  )
  .compile()
  val packed = (
    ((bytes[0].toInt() and 0xFF) shl 24)
        or ((bytes[1].toInt() and 0xFF) shl 16)
        or ((bytes[2].toInt() and 0xFF) shl 8)
  )
  val equal = first or second == third
  val compared = (
    FIRST_VERY_LONG_PERMISSION
        or SECOND_VERY_LONG_PERMISSION
        or THIRD_VERY_LONG_PERMISSION
  ) == permissions
  for (i in 10 downTo 0 step 2) {
    println(i)
  }
  (
    UPDATE
        TABLE SERIES
        SET (SERIES.LAST_BOOK to SERIES.FIRST_BOOK)
        WHERE (SERIES.LAST_BOOK IS_NOT SERIES.FIRST_BOOK)
  )
  addLast(
    node,
    LIST_ON_COMPLETION_PERMISSION
        or LIST_CHILD_PERMISSION
        or LIST_CANCELLATION_PERMISSION
  )
  case(
    query = INSERT
        INTO PERSON
        COLUMNS PERSON.AGE
        SELECT SELECT
          .COLUMN(PERSON.AGE)
          .FROM(PERSON)
          .WHERE(PERSON.ID IS 3L),
    plan = 2
  )
  items.map {
    (
      SELECT
          FROM TODO_ITEM
          WHERE (TODO_ITEM.LIST IS it)
          ORDER_BY TODO_ITEM.TITLE.ASC()
          LIMIT 10
    )
  }
  whenCreating(3) {
    withoutViews()
  } and whenCreating(1) {
    withRootViews()
  } then {
    check()
  }
  return (
    SELECT
        FROM TODO_ITEM
        WHERE (TODO_ITEM.LIST IS listId)
        ORDER_BY TODO_ITEM.TITLE.ASC()
        LIMIT 10
  )
}

fun afterClassHeader() {
  class Local
  UPDATE TABLE SERIES SET (SERIES.LAST_BOOK to SERIES.FIRST_BOOK) WHERE (SERIES.LAST_BOOK IS_NOT SERIES.FIRST_BOOK)
}

val commented = (
  SELECT // everything
      // from the books
      FROM BOOK
      LIMIT /* few */ 10
)
.execute()

val searchPlan = (
  SELECT
      .COLUMNS(
        TODO_ITEM,
        HIGHLIGHT(TODO_ITEM_FTS.TITLE, MATCH_START, MATCH_END)
      )
      FROM TODO_ITEM
      WHERE (TODO_ITEM_FTS MATCH searchTerms)
)
.compile()

fun firstCalls() {
  val short = SELECT.COLUMN(BOOK.ID) FROM BOOK LIMIT 10
  val single = (
    SELECT
        .COLUMN(IMMUTABLE_VALUE_WITH_FIELDS.ID)
        FROM IMMUTABLE_VALUE_WITH_FIELDS
        LIMIT 10
  )
  val nested = (
    SELECT
        .COLUMNS(
          TODO_LIST,
          (
            SELECT
                .COLUMN(COUNT())
                FROM TODO_ITEM
                WHERE (TODO_ITEM.LIST IS TODO_LIST.ID)
          )
          .asScalar() AS "items_count"
        )
        FROM TODO_LIST
        ORDER_BY TODO_LIST.NAME.ASC()
  )
  val flags = (
    header.toInt()
        or firstPermission.toInt()
        or secondPermission.toInt()
        or third.toInt()
  )
  val property = (
    PERMISSIONS.FIRST_VERY_LONG
        or PERMISSIONS.SECOND_VERY_LONG
        or PERMISSIONS.THIRD_LONG
  )
  val chain = (
    SELECT.DISTINCT.COLUMNS(BOOK.ID, BOOK.TITLE)
        FROM BOOK
        WHERE (BOOK.AUTHOR IS author)
        LIMIT 10
  )
  val inArgument = compile(
    SELECT
        .COLUMNS(BOOK.ID, BOOK.TITLE)
        FROM BOOK
        WHERE (BOOK.AUTHOR IS author)
        LIMIT 10
  )
  val commented = (
    SELECT /* why */
          .COLUMNS(BOOK.ID, BOOK.TITLE)
        FROM BOOK
        WHERE (BOOK.AUTHOR IS author)
        LIMIT 10
  )
}

fun shortClauses(): Any {
  val single = (SELECT FROM TODO_LIST).count()
  val bare = SELECT FROM BOOK ORDER_BY BOOK.ID.ASC()
  val update = (
    UPDATE
        TABLE BOOK
        SET (BOOK.READ to true)
  )
  .execute()
  val called = (
    SELECT
        .COLUMN(BOOK.ID)
        FROM BOOK
        WHERE (BOOK.ID IS 1L)
  )
  val subquery = SELECT
    .COLUMN(BOOK.ID)
    .FROM(BOOK)
    .WHERE(
      EXISTS(
        SELECT
            FROM PAGE
            WHERE (PAGE.BOOK IS 1L)
      )
    )
  val packed = (
    red
        or (green shl 8)
        or (blue shl 16)
  )
  val between = BOOK.ID BETWEEN 1L AND (last - 1L)
  val leading = (red shl 16) or green or blue
  val written = (
    SELECT
        FROM BOOK
        ORDER_BY BOOK.ID.ASC()
  )
  val writtenArgument = compile(
    (
      SELECT
          FROM BOOK
          LIMIT 10
    ),
    SELECT FROM BOOK LIMIT 10
  )
  val writtenOperand = (id BETWEEN first AND last) to "between"
  val writtenSubquery = BOOK.ID IN (SELECT COLUMN PAGE.BOOK FROM PAGE)
  val writtenAsserted = (source lookup key fallback other)!!
  val writtenAfterValue = (BOOK.ID BETWEEN 1L AND 3L).not()
  if (ready and (count > 0) and open) println()
  while (ready and !(closed or (count > 0) or open)) {
    println()
  }
  when {
    ready and (count > 0) and open -> println()
  }
  if ((ready and closed or open)) println()
  for (i in start until (end - 1) step 2) {
    println(i)
  }
  for (i in (start until end step 2)) {
    println(i)
  }
  for (i in (start until end step 2).reversed()) {
    println(i)
  }
  if ((ready and closed or open).not()) println()
  if ((ready and closed or open)[0]) println()
  when (size) {
    in start until (end - 1) step 2 -> println()
    is Int if ready and (count > 0) and open -> println()
  }
  println("${red or (green shl 8) or blue}")
  println(
    "${
      when (size) {
        1 -> red or (green shl 8) or blue
        else -> 0
      }
    }"
  )
  println(
    if (ready) {
      (
        red
            or (green shl 8)
            or blue
      )
    } else {
      (
        red
            or (green shl 16)
            or blue
      )
    }
  )
  when (val color = red
      or (green shl 8)
      or blue) {
    else -> println(color)
  }
  consume(
    fun() = red
        or (green shl 8)
        or blue
  )
  return (
    SELECT
        FROM BOOK
        WHERE (BOOK.ID IS 1L)
  )
}
