package a

const val PLAIN = "Cannot generate code for $names: they map to the " +
    "same column"
const val SHORT = "first part" + "second part"
val query = """SELECT "person"."id", "pet"."name" ${joinSql("RIGHT")} """ +
    """ORDER BY "pet"."id" ASC"""
val terminated = """CREATE TABLE IF NOT EXISTS "authors" ("id" INTEGER PRIMARY KEY)""" + "\n"

fun message(state: State) = when {
  state != null -> "$expression is only part of the selected entity; select it to " +
      "read it"
  else -> throw IllegalStateException(
    "The parser stopped at this token: " +
        token +
        " and could not go on"
  )
}
