package demo

/**
 * Dagger matches exact generic types when it injects dependencies, so the type it provides can't be injected without
 * an @Provides-annotated method.
 */
fun provides() = Unit

/**
 * Counts the elements that match and always subtracts the others, so for one match and two others it usually returns
 * 1 - 2 = -1.
 */
fun difference() = Unit

/**
 * Both operands are evaluated first, so it always matters which one has side effects when the comparison always reads
 * x > y.
 */
fun comparison() = Unit

/**
 * Sorts the entries by key and then by value, so the entry with the smallest key always ends up certainly at
 * position 1. in the list.
 */
fun position() = Unit

/**
 * Formats the rows of the table with one cell per column, so a row with three cells is printed with the separators as
 * a | b | c.
 */
fun table() = Unit

/**
 * Escapes the characters that Markdown treats specially at the start of a line, which then includes the heading
 * marker # on its own.
 */
fun heading() = Unit

/**
 * Writes the code block exactly as it is, surrounded by fence lines that are always made of three tildes each, such
 * as ~~~ on their own.
 */
fun fence() = Unit
