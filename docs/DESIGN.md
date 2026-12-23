# KotlinFormat design

KotlinFormat pairs SwiftFormat-style rewrite rules with ktfmt-style deterministic layout. This document is the
reference for what the formatter does and why. Change it in the same commit as any rule or layout change.

## Output contract

- Output depends only on the parsed code, the [options](#configuration) and the formatter version. Code that differs
  only in whitespace formats to the same output. The only parts of the input layout that survive are blank lines (capped
  at one) and comment placement, which has one exception: see [Comments](#comments). The indentation of a block
  comment's continuation lines relative to the line the comment starts on counts as comment content, not whitespace.
- There are no hidden inputs: no locale-sensitive string operations, no hash-ordered iteration, no dependence on file
  order or threads. Output uses `\n` line endings and ends with a single newline. A UTF-8 byte order mark at the
  start of the input is dropped, like `\r\n` line endings: neither is code, and the Kotlin compiler reads the file the
  same without them. Positions in error messages count columns without it.
- Formatting never changes meaning. Line breaks only go where Kotlin allows them: breaking before `.`, `?.`, `?:`,
  `&&` and `||` is safe, while breaking after `return`, before a binary operator such as `+`, or before a trailing
  lambda changes meaning.
- Layout changes only whitespace outside string literals, with two exceptions: an `if` that doesn't fit on one line, or
  a statement `if` wider than 65 characters, gets braces around every branch, and a chain of infix calls that breaks
  outside brackets gets parentheses around it (see [Infix calls](#infix-calls)). Braces already in the input stay, so a
  braced branch is laid out as a block even when it would fit. Braces and parentheses that layout adds count as if the
  input had them, so the output is a fixed point and is the same as for the input with them. Inside a raw string, layout
  changes only indentation that `.trimIndent()` or `.trimMargin()` removes, so the string's value stays the same (see
  [Strings](#strings)).

## Pipeline

1. **Parse** with our own lexer and grammar of Kotlin 2.5.0 into a syntax tree (see [Syntax tree](#syntax-tree)).
   Indentation before the first token is dropped first, and as much of it from the continuation lines of a block comment
   that starts the file. The parser attaches a comment that starts the file to the declaration below it only when
   nothing precedes the comment, and output never starts with whitespace, so an indented first comment would otherwise
   parse differently in the output.
2. **Rewrite** with the rules below. Each rule turns the tree into text edits. Rules run in a fixed order, pass
   after pass, until every rule has run on the final text without making an edit. Rules see the tree, not
   whitespace, and make no edits on their own output.
3. **Lay out** by converting the tree into a Wadler/Oppen-style document of text, groups, indents and possible line
   breaks, then printing it within the line width. The original whitespace is ignored. Whether an `if` gets braces is
   only known once it is printed, and braces change other layout decisions, such as whether a chain breaks or a property
   gets blank lines around it. So when printing adds braces, or parentheses around a chain of infix calls, the output is
   laid out again, until a pass adds none. The same happens when printing moves a KDoc that followed code on its line to
   a line of its own, because only a KDoc that starts its line is laid out. It also happens when the parameters of only
   some cases of a sealed type break, so that [all of them](#parameter-lists) do.
4. **Check** by re-parsing the output and comparing its tree with the rewritten input, ignoring whitespace. When
   layout returns the rewritten text unchanged, as it does for code that is already formatted, there is nothing to
   compare and the check is skipped. After a pass that added braces or moved a KDoc, the output was parsed to be laid
   out again, and when that prints the same text, its tree is the one compared.

### Syntax tree

The formatter is a standalone Rust program in `rust/`. It has a lexer and a parser of its own and doesn't depend on the
Kotlin compiler, so it starts in milliseconds and needs no JVM.

- The lexer keeps every token's UTF-8 byte range, comments and whitespace included. The recursive descent parser records
  where each construct starts and ends, and then builds a flat tree in preorder. It checks that the tokens cover the
  input in order. A script has a script body as an extra level.
- Nodes have the kinds of the compiler's tree, such as `CALL_EXPRESSION`, and comments attach to the same nodes as
  there. Each node stores its parent, the end of its subtree and its siblings, and an index links the nodes of one kind
  in source order, so a rule visits only the kinds it needs. A finished tree never changes. A KDoc is a single comment
  token.
- The layout document lives in an arena per worker, which each layout pass resets.
- A syntax error gives a position but no reason, because the compiler reports the same mistake with a better message.
  Code with more than 192 open brackets inside each other counts as a syntax error, which keeps the recursion within the
  stack.

New Kotlin syntax needs a change to the lexer, the grammar or the tree. `rust/examples/compare_trees.rs` compares every
node's kind and source range, comments included, with the tree of the compiler's own parser, which the Gradle project
`compiler-trees` prints. It leaves out string contents, empty nodes and the trailing comments of parameters, which our
tree keeps next to the parameter. To move to a new Kotlin version, upgrade `kotlin` in `gradle/libs.versions.toml`, run
the comparison on the fixtures and on real code, and change the version the parse warning names.

### Safety checks

- A layout change that alters the tree fails formatting instead of writing the file. The tree comparison catches line
  breaks that change meaning, such as `a +\n b` becoming `a\n+ b`. It treats a single-statement `{ … }` `if` branch as
  equal to the bare statement, and a chain of infix calls in parentheses as equal to the bare chain, so the braces and
  parentheses layout adds are the only token changes it accepts. A `//` comment next to an annotation may also move, but
  its text must stay the same. A raw string that is the receiver of `.trimIndent()` or `.trimMargin()` is compared by
  the value that call returns. Whether the parser put a comment inside the node next to it or beside that node doesn't
  count, because it depends on line breaks: in `{ /* first */ val a = 1` the comment is a sibling of the property, and
  on a line of its own above the property it is part of it.
- Output that doesn't parse fails formatting. The position in the message refers to the formatted output.
- A rule that produces unparseable code, removes or changes a comment, or still makes edits in the last of 10 passes
  fails formatting. The message names the rule.
- Each of these is an internal formatter error: its message says so and that the file is left unchanged. Only a syntax
  error means that the input doesn't parse, and only its position refers to the input.

### Unsupported nodes

Nodes without a layout yet are copied through: their original text, re-indented relative to the line they start on.
Multi-line string literals are kept exactly, except the raw strings described in [Strings](#strings). Each is recorded
as a fallback, and the `corpus` example ranks them, which shows what to lay out next. Fallbacks are temporary and must
never be relied on for canonical output.

## Rewrite rules

Rules run in this order. Each can be disabled through the option `disabledRules` by its id.

### `redundantSemicolons`

Removes semicolons that only end a statement or a `when` entry. One followed by more code on the same line, also
after a `/* … */` comment, becomes a line break, unless the semicolon starts its line.

```kotlin
init { load(); start() }    →    init {
                                   load()
                                   start()
                                 }
```

Semicolons are kept after an empty body (see below), and before a line starting with `{`, `(`, `[`, `++` or `--`, where
removing them could join two statements. For example, `make();` followed by `{ kept() }` would otherwise turn the block
into a trailing lambda. A labeled or annotated lambda, `l@{ … }` or `@A { … }`, keeps the semicolon before it for the
same reason. So does a companion block after a class or object without a body, as in `class Empty; companion { … }`:
Kotlin would read its `companion` as part of the header.

Kotlin's parser makes a semicolon directly before `else` part of the `if` it follows, also when that `else` starts a
`when` branch, as in `a -> if (b) x(); else -> y()`. It only ends the branch, so it goes too: `if (a) x(); else y()`
becomes `if (a) x() else y()`.

A semicolon after a `when` entry goes, so `val x = when (y) { 1 -> a; else -> b }` gets one entry per line like any
other `when`. Entries need no separator at all, so nothing after the semicolon can join the next entry to the body,
with one exception: a condition that starts with a lambda, plain, labeled or annotated. In
`when { a -> load(); { f } -> t }` the lambda would become a trailing lambda of `load()`, so that semicolon stays.

A semicolon that ends an empty body stays, wherever it is, because without it the next statement or `else` would
become the body: `if (a);`, `if (a); else b()`, `else ;` and a loop with no body, also one that is labeled or is
itself a branch, as in `if (a) while (next());`.

A semicolon between two accessors of a property goes too. When the next accessor is on the same line it becomes a line
break, because `get() = field + 1 set(value) { … }` would read `set` as an infix call on `field + 1`:

```kotlin
var count = 0                                          →    var count = 0
  get() = field + 1; set(value) { field = value - 1 }         get() = field + 1
                                                              set(value) {
                                                                field = value - 1
                                                              }
```

One after the last accessor stays. In a script, the next statement could otherwise become an accessor: after
`var count = 0` and `get() = field + 1`, a statement `set(2)` on the next line would be the property's setter.

In an enum, the `;` after the last entry goes when only `}` follows it, also after a trailing comma. When members
follow, it stays, because Kotlin requires it there. So does the `;` that starts an enum with members but no entries.
Semicolons after the members go like in any other class body.

```kotlin
enum class Color { RED, GREEN, ; }                →    enum class Color {
                                                         RED,
                                                         GREEN
                                                       }

enum class Empty { ; fun next() = 1; ; }          →    enum class Empty {
                                                         ;

                                                         fun next() = 1
                                                       }
```

A semicolon on a line of its own goes together with that line, so removing it leaves no blank line behind: `a()`, `;`
and `// note` on three lines become `a()` and `// note`, as `a();` and `// note` do. Several such lines in a row all
go. A blank line above or below one stays, and blank lines on both sides collapse to one like any other blank lines.

Semicolons outside any declaration at the top level of a file go the same way: one that starts the file, follows the
package directive or the imports, or stands between two declarations. The file then formats exactly as it would
without the `;` line, so a comment above it stays where it was:

```kotlin
// Shared constants    →    // Shared constants
;                           val limit = 10
val limit = 10
```

### `expressionBody`

Turns a block body that only returns a value into an expression body, for functions and getters.

```kotlin
fun one(): Int { return 1 }    →    fun one(): Int = 1

val size: Int                  →    val size: Int
  get() { return 1 }                  get() = 1
```

Only declarations with an explicit type are changed, so the declared type stays the same. A block body without a
return type returns `Unit`, and converting it could change the type or break explicit API mode. Blocks with comments
outside the returned expression are left alone so no comment is lost. So is a function followed by a statement that
starts with a lambda, which would otherwise become the last argument of the call the expression body ends with:

```kotlin
fun one(): Int {
  return first()
}
{ second() }
```

### `redundantType`

Removes a declared type that the declaration's expression infers to anyway.

```kotlin
private val retries: Int = 3          →    private val retries = 3
private fun label(): String = "x"     →    private fun label() = "x"
private val max: Int                 →    private val max get() = 10
  get() = 10
```

The expression is a function's expression body, a property initializer, or the expression-body getter of a `val`
without an initializer. The formatter has no type information, so `typeInference` sets which
expressions it trusts. Each level includes the ones before it:

- `LITERALS`: a literal of exactly the declared type: `Int`, `Long`, `Double`, `Float`, `Boolean`, `Char` or
  `String`. Always safe. Integer literals count in every form, decimal, hex or binary. One without a suffix is an
  `Int` only up to `Int.MAX_VALUE`, and one with `L` is a `Long`.
- `NAMED_CALLS` (default): also calls whose name says what they create: a constructor of exactly the declared type,
  or a Kotlin collection factory returning it (`emptyList`, `listOf`, `mutableMapOf`, `arrayOf` and so on). For
  generic calls, the declared type arguments move onto the call, so the result keeps exactly the declared type.
- `EXPRESSIONS`: also other calls, chains and references assigned to a `val` or returned from a function, as in
  `private val names: List<String> = users.map(User::name)`. A declared supertype is replaced by the inferred type.

With `explicitApi` (default), only `private`, `internal` and local declarations change, because explicit
API mode requires public and protected declarations to state their types. Turn it off for code that doesn't use
explicit API mode.

```kotlin
private val parser: Parser = Parser()                        →  private val parser = Parser()
private val buffer: ArrayList<Byte> = ArrayList()            →  private val buffer = ArrayList<Byte>()
private val items: List<String> = emptyList()                →  private val items = emptyList<String>()
private val names: MutableList<CharSequence> = mutableListOf("a")
                                                             →  private val names = mutableListOf<CharSequence>("a")
```

A factory's type arguments are dropped instead when its arguments infer exactly the declared element types: literals
of exactly those types, or `key to value` pairs of them for maps. Anything else keeps them, because the arguments
would otherwise decide the type: integer literals adapt to the declared type, an invariant `MutableList<Number>`
would become `MutableList<Int>`, and lambdas or callable references may not compile without it.

```kotlin
private val ids: List<Int> = listOf(1, 2)               →  private val ids = listOf(1, 2)
private val limits: Map<String, Int> = mapOf("a" to 1)   →  private val limits = mapOf("a" to 1)
private val longs: List<Long> = listOf(1, 2)            →  private val longs = listOf<Long>(1, 2)
private val users: List<User> = listOf(user)            →  private val users = listOf<User>(user)
```

With `EXPRESSIONS`, references and calls count as inferring their own type for non-nullable element types of a
`val`, so `listOf(user)` keeps no type arguments either.

`NAMED_CALLS` trusts names, so it skips files where a name might mean something else: files that declare a function
with the called name, explicitly import a collection factory from outside Kotlin, declare an `operator fun invoke`
in a class with the called name, or use `*` imports. A shadowing function declared elsewhere in the same package is
the remaining risk. The declared type must name exactly what the call creates, so these keep their types:

```kotlin
private var state: State = Idle()                    // declared base type
private val items: Collection<String> = emptyList()  // emptyList() returns a List
private val repo: Repo = get()                       // unknown generic function
```

These keep their types at every level:

```kotlin
private val timeout: Long = 30            // 30 alone is an Int
private val mask: UInt = 0xFFu            // unsigned types are not among the literal types
private val nickname: String? = "svc"     // would become non-null
private var value: Number = 1             // declared base type
private val name: String by lazy { "x" }  // delegate
private val items: List<String>           // explicit backing field: the declared type is the point
  field = mutableListOf()
```

`EXPRESSIONS` never changes `var`s or nullable types, which later assignments may rely on. It never changes
zero-argument calls such as `emptyList()`, whose type arguments may come only from the declared type; lambdas,
callable references, `if`, `when`, `try` and operators, whose types may depend on the declared type or widen; or
expressions that refer to the declaration itself, which would make inference recursive.

A type with a comment in the removed text stays, so no comment is lost.

A property whose getter declares a return type keeps its own type until
[`redundantAccessorType`](#redundantaccessortype) has removed the getter's, which it does when the two are written the
same. The property's type then goes or stays by the rules above, so both of these end the same way:

```kotlin
private val max: Int get(): Int = 10    →    private val max get() = 10
private val max: Int get() = 10         →    private val max get() = 10
```

A type never moves from the getter to the property: `private val max get(): Int = 10` stays as it is. With
`redundantAccessorType` disabled, a property with a typed getter keeps both types.

### `emptyClassBody`

Removes empty bodies from classes, interfaces, objects, companion objects and enum entries.

```kotlin
object Empty {}    →    object Empty
```

Object expressions keep theirs, because Kotlin requires it: `object : Marker {}`. So do companion blocks,
`companion {}`, whose `companion` would otherwise become a modifier of the next declaration, a declaration followed by a
statement that starts with a lambda, which would otherwise become its body, and a declaration followed by a companion
block, whose `companion` would otherwise become part of its header.

The line break after a `//` comment before the body stays, so the comment doesn't swallow the code that follows.

### `sortImports`

Sorts imports in IntelliJ's default Kotlin layout and removes duplicates: all other imports first, then `java`, `javax`
and `kotlin` imports, then alias imports, each group sorted lexicographically and with no blank lines between groups.
`javafx` and `kotlinx` imports are in the first group. Following IntelliJ means its Optimize Imports and the formatter
agree on the order. Package and import lines are written without spaces around `.`
regardless of the input, so imports that differ only in spacing sort the same and count as duplicates. Import lists
containing comments are left alone.

### `clarifyingParentheses`

Wraps every `&&` operand of `||` in parentheses, so precedence is visible without knowing that `&&` binds tighter.
The parentheses change no meaning, and Android Studio's inspections don't warn about them as redundant.
[`redundantParentheses`](#redundantparentheses) never removes them, because it leaves operands alone.

```kotlin
val ok = a && b || c            →  val ok = (a && b) || c
val any = a && b || c && d      →  val any = (a && b) || (c && d)
```

### `redundantWhenBraces`

Removes the braces around a `when` entry body that is a single statement.

```kotlin
is Start -> {                              →  is Start -> pongRef.tell(Ball(0), self)
  pongRef.tell(Ball(0), self)
}
```

Braces stay around a body with comments, a lambda (`-> { { work() } }` would otherwise become a block), a declaration,
and an assignment or a loop in a `when` used as a value, where a bare `-> count = 1` doesn't compile. They also stay when
the next entry's condition starts with a lambda, which would otherwise become an argument of the body's call.

### `loopBraces`

Puts braces around every loop body that doesn't have them. A `//` comment at the end of the body's line moves inside
with it, so it stays on the statement it explains. A comment between the loop's header and its body leaves the loop
alone. So does a body like `l@{ … }`, which is already a block: inside another pair of braces it would be a lambda that
never runs.

```kotlin
for (i in 0 until size) array[i] = other[i]    →    for (i in 0 until size) {
                                                      array[i] = other[i]
                                                    }
while (cur.isRemoved) cur = cur.prevNode // up →    while (cur.isRemoved) {
                                                      cur = cur.prevNode // up
                                                    }
```

### `redundantTemplateBraces`

Removes the braces around a template that is a plain name or `this`.

```kotlin
"${name} and ${this}"    →    "$name and $this"
```

Braces stay when the next character would become part of the name, as in `Per${prefix}Node`, and around anything more
than a plain name, such as `${a.b}`, a backticked name or a template with comments.

### `modifierOrder`

Sorts modifier keywords into the order of the Kotlin coding conventions: `public`, `protected`, `private`, `internal`,
`expect`, `actual`, `final`, `open`, `abstract`, `sealed`, `const`, `external`, `override`, `lateinit`, `tailrec`,
`vararg`, `suspend`, `inner`, `enum`, `annotation`, `fun`, `companion`, `inline`, `value`, `infix`, `operator`, `data`,
`error`.

```kotlin
override public fun load()              →    public override fun load()
data private class Point(val x: Int)    →    private data class Point(val x: Int)
inline actual val isRemoved: Boolean    →    actual inline val isRemoved: Boolean
```

Only keywords move, and only into positions that keywords already occupy, so annotations and context receivers between
them stay where they are. A list with a comment is left alone, and so is one with `noinline`, `crossinline`, `reified`,
`in` or `out`, which the conventions give no position. The `fun` of `fun interface` never moves.

### `redundantUnit`

Removes `: Unit` from a function with a block body, where `Unit` is the default anyway. Explicit API mode doesn't
require it there.

```kotlin
override fun run(): Unit { work() }    →    override fun run() { work() }
```

Expression bodies keep it, because it is the declared type there. Functions without a body, such as interface,
`abstract` and `expect` functions, are left alone. A type that isn't exactly `Unit` (`kotlin.Unit`, `Unit?`,
`@Ann Unit`) stays, and so does one with a comment between `)` and the type. A function with a `return` that has a
value anywhere in its body, nested functions included, keeps its type too, as in `if (enabled) return compute()`. A
labeled `return@map 0` that belongs to a lambda doesn't count.

The formatter resolves no names, so it skips files that declare a class, object, type alias or type parameter named
`Unit`, or import another `Unit`. A `Unit` from a `*` import or the same package is the remaining risk. It only matters
for a function that never returns normally, because any other function with a block body needs a `return` with a value
to have that type.

### `emptyCallParentheses`

Removes an empty `()` before a trailing lambda.

```kotlin
list.forEach() { println(it) }    →    list.forEach { println(it) }
```

The callee must be a plain name: in `foo()() { }` the lambda belongs to the second call, and removing its parentheses
would pass the lambda to `foo`. A callee named like a soft or modifier keyword, such as `get`, `set` or `suspend`, keeps
its parentheses so it can't be read as that keyword. Calls with a labeled or annotated lambda are left alone, and so are
those with a comment inside the parentheses or before the lambda, so no comment is lost. Supertype constructor calls and
enum entries are not calls with a lambda and are unaffected: `class Child : Base() { … }` keeps its parentheses.

### `redundantConstructorKeyword`

Removes `constructor` from a primary constructor that has no annotation or modifier, where the keyword is optional.

```kotlin
class Repository constructor(db: Database)    →    class Repository(db: Database)
```

A primary constructor with an annotation or modifier needs the keyword, so `class Api @Inject constructor(…)` and
`class Token private constructor(…)` keep it. A comment directly before the keyword or between it and `(` leaves the
constructor alone, so no comment moves.

### `emptyPrimaryConstructor`

Removes a primary constructor with no parameters, annotations or modifiers. The class gets the same no-argument
constructor implicitly.

```kotlin
class Plain()                  →    class Plain
class Child() : Base(), Api    →    class Child : Base(), Api
annotation class Marker()      →    annotation class Marker
```

`actual` and `external` classes are rewritten too, because they get the same implicit constructor. The supertype
layout doesn't change: an empty `()` already lays out like no constructor (see [Class headers](#class-headers)).

A class with a secondary constructor keeps it: the secondary constructor may delegate to `this()`, and without a
primary constructor the class has no default one. So do an `expect` class and a class inside one, which get no implicit
constructor, and `data`, `value` and `inline` classes and interfaces, where an empty `()` is an error the formatter
doesn't hide. A comment inside the `()` or directly before it leaves it alone, so no comment is lost. The `()` also
stays when it ends the class header and what follows would be read as part of the header: a secondary constructor or a
companion block of the enclosing class, or a statement starting with `(`, `constructor`, a modifier keyword or an
annotation.

```kotlin
class Outer {
  class C()                  // without (), the next line becomes C's primary constructor
  constructor(x: Int) { … }
}
```

### `redundantReturn`

Removes a bare `return` that is the last statement of a block body of a function, anonymous function, accessor or
secondary constructor. A bare `return` only compiles where the body returns `Unit`, so one at the very end does
nothing. A `;` directly after it goes with it.

```kotlin
fun only() { return }    →    fun only() {}

fun finish() {           →    fun finish() {
  work()                        work()
  return                      }
}
```

Only a bare `return` is removed, never one with a value. A `return` nested in a trailing `if`, `when` or `try` stays,
and so do labeled returns and returns in lambdas, where a bare `return` leaves the enclosing function. A `return` with a
comment directly before or after it is left alone, so no comment is lost.

### `unusedImports`

Removes imports the file doesn't use. The formatter resolves no names, so it only removes an import whose name appears
nowhere in the file outside the import list and the `package` line. In a file that uses only `Parser` and `Writer`:

```kotlin
import app.Parser     →    import app.Parser
import app.Unused          import io.Writer
import io.Writer
import io.Old as Gone
```

Any occurrence of the name counts as a use, even one that means something else: a declaration, a named argument or a
member access such as `user.name`. Every word in a KDoc comment counts, so an import used only in a `[Name]` link or
after `@see` stays. A name that only appears in a `//` or `/* */` comment doesn't count.

Names the compiler calls implicitly are always kept: the delegate operators `getValue`, `setValue` and
`provideDelegate`, `invoke`, `iterator`, `next` and `hasNext`, `contains`, `get` and `set` for indexing, `componentN`,
`equals` and `compareTo`, the arithmetic, unary, range and augmented-assignment operators such as `plus`, `inc`,
`rangeTo` and `plusAssign`, `of` for collection literals, and `assign` from Gradle's assignment plugin.

An aliased import is removed only when neither the alias nor the original name is used, because an alias also hides the
original name from `*` imports: without it, a use of the original name could refer to something else. `*` imports are
never removed. An import list containing a comment is left alone.

### `negatedOperators`

Replaces a negated `is`, `in` or equality check with the negated operator. Negating a check that is already negative
gives the positive one.

```kotlin
if (!(value is String))    →    if (value !is String)
if (!(item in items))      →    if (item !in items)
val differs = !(a == b)    →    val differs = a != b
val same = !(a !== b)      →    val same = a === b
```

Dropping the parentheses must not let the operator group differently, so the rule only rewrites where the check stands
on its own: a condition, an operand of `&&` or `||`, the right side of an assignment, a value argument, a `when`
condition without a subject, a `when` branch body, an initializer, a function body, a `return` value, or inside
parentheses or a string template. As an operand of another operator it stays: `x == !(a == b)` would become
`x == a != b`, which means `(x == a) != b`. Line breaks inside the parentheses become spaces, because without the
parentheses a line break could end the expression early.

The check also stays when what follows would join its right side, as in `!(a == if (c) d else a) && e`, where `&& e`
would become part of the `else` branch, and when it contains `<` or `>` next to a `,` or `->`, where the result could
read as type arguments: `f(!(a == b < c), d > (e))` would become a call `b<c, d>(e)`. An `is` check before a `when`
arrow on a type that ends in `)` or contains `->`, as in `!(x is () -> Unit) -> log(x)`, an inner expression that starts
with an annotation, a label or `{`, and anything with a comment are left alone too, the type check for the same reasons
as in [`redundantParentheses`](#redundantparentheses).

### `nullComparisonOrder`

Puts `null` on the right of `==`, `!=`, `===` and `!==`, where it reads as a question about the other side.

```kotlin
if (null == name) return    →    if (name == null) return
val set = null !== cached   →    val set = cached !== null
```

`null == null` stays. So does a comparison whose other side is open on the right, such as `null == if (c) a else b`,
where `== null` would become part of the `else` branch, and one containing `<` or `>` next to a `,` or `->`:
`f(a < b, null == c > (d))` would become a call `a<b, c>(d)`. The other side moves only when it starts with a name, a
literal, `this`, `super`, `when`, `object` or `try`; anything else, such as `(x)`, `-x`, a lambda or an annotated
expression, stays behind `null`. A comparison with a comment inside is left alone.

### `redundantElseBraces`

Removes the braces around an `else` block that holds only an `if`, so the chain reads as `else if`. Nested blocks
flatten in one go.

```kotlin
if (a) {                 →    if (a) {
  first()                       first()
} else {                      } else if (b) {
  if (b) {                      second()
    second()                  } else {
  } else {                      third()
    third()                   }
  }
}
```

A block with anything besides the `if`, or with a comment outside it, stays. The rule only rewrites an `if` that stands
on its own: a statement, a branch body, a `when` branch body, the right side of an assignment, an initializer, a
function body, a `return` value, a value argument or inside parentheses. An `if` used as an operand, as in
`1 + if (a) 1 else { if (b) 2 else 3 }`, stays.

When an `else` follows and the inner chain doesn't end in an `else`, the braces stay, because that `else` would attach
to the inner `if`: `if (p) if (a) x() else { if (b) y() } else z()`. They also stay when the inner `if` contains `<` or
`>` and a `,` or `->` follows, where the result could read as type arguments, and when the next statement starts with a
lambda, which would otherwise become an argument of the call the chain ends with.

An inner chain without a final `else` keeps its braces where its value becomes the result of a lambda or a script.
Kotlin treats such a chain as a statement there, so the value would change: `run { if (a) 1 else { if (b) 2 } }` returns
`1` when `a` is true, but `run { if (a) 1 else if (b) 2 }` always returns `Unit`. Elsewhere the value of such a chain is
either unused or an error in both forms.

### `redundantParentheses`

Removes parentheses around a whole value, condition or statement, and the inner pair of doubled parentheses anywhere.

```kotlin
val total = (size + 1)                     →    val total = size + 1
if ((sum > 0)) log(sum)                    →    if (sum > 0) log(sum)
return(sum)                                →    return sum
(mode == FIRST || mode == SINGLE) -> 1     →    mode == FIRST || mode == SINGLE -> 1
val text = ((size)).toString()             →    val text = (size).toString()
```

The outer parentheses go when they enclose a whole position: a value argument or index, an initializer, a parameter
default, an expression body, the operand of `return` or `throw`, the right side of an assignment, an `if`, `while` or
`do`-`while` condition, a `when` subject or condition, a `for` range, an `if` or `when` branch body, a template
`${…}`, a property delegate, or a whole statement. A space takes their place where two words would otherwise run
together, as in `return(sum)`. Line breaks inside them become spaces, because without the parentheses a line break
could end the expression early: `(total` followed by `+ extra)` on the next line would become `total` and a separate
`+extra`.

Parentheses around an operand, a receiver or a callee stay, including the operands of `is`, `as`, `in` and `?:`.
`(a).b` and `(a)()` can resolve differently from `a.b` and `a()`: `(a)()` calls `invoke` on the value `a`, while `a()`
prefers a function named `a`. Operand parentheses are also often written for clarity, and
[`clarifyingParentheses`](#clarifyingparentheses) adds some itself. A doubled pair in such a place loses only its inner
pair: `((size)).toString()` keeps `(size)`.

The rule leaves parentheses alone where removing them could change how the code parses or what the compiler accepts:

- Content with `<` or `>` next to a `,` or `->`, where the result could read as type arguments:
  `check((a < b), c > (d))` would become a call `a<b, c>(d)`.
- An `if` or `when` without `else`, or a `try` or branch that ends in one, as a statement or branch body. Inside
  parentheses Kotlin treats it as an expression and rejects it, while on its own it is a statement and compiles:
  `run { (if (flag) 1) }` doesn't compile, `run { if (flag) 1 }` does.
- Content that would join what follows: an `if` without `else` before an `else`, as in
  `if (flag) (if (a > b) log(a)) else log(b)`, a call before a lambda on the next line, which would become its
  trailing lambda, and a `try` before a call named `catch` or `finally`, which would become another clause.
- A type before a `when` arrow that ends in `)` or contains `->`. After `(x is (Int)) ->` the arrow would continue the
  type as a function type, and `x is () -> Unit -> log(x)` would put two arrows in a row.
- Content that starts with `{` as a statement or branch body, where it would become a block instead of a lambda, or
  with `fun`, which would start a function declaration there, unless it is a whole anonymous function.
- Content that starts with an annotation or a label, as in `(@Suppress("UNCHECKED_CAST") x as List<String>)`, so it
  stays clear what they apply to.
- A chain of two or more [infix calls](#infix-calls). Its parentheses are what lets each call start a line, so they
  stay, also when the chain is short enough for one line.
- An assignment. Inside parentheses it doesn't compile, and without them it would either compile or, as an argument,
  become a named one: `log((total = 2))` would become `log(total = 2)`.
- A statement that starts with a soft or modifier keyword used as a name, next to a declaration or a `try` it would
  join: after `val read: Int`, `(get())` would become a getter, and `(data)` before `class Holder` would become a
  modifier.
- A comment inside the parentheses and outside any nested brackets, so no comment is lost and no code is joined onto
  the line of a `//` comment. The braces of an `if` branch with a single expression don't count as brackets here, since
  layout may be what adds them.

### `redundantAccessorType`

Removes the parameter type of a setter and the return type of a getter where they only repeat the property's type.

```kotlin
var limit: Int = 0                   →    var limit: Int = 0
  set(value: Int) { field = value }         set(value) { field = value }
val size: Int get(): Int = 3         →    val size: Int get() = 3
```

A setter's parameter always has the property's type, so its type goes also when the property's type is inferred or
written as a type alias. It stays when it or the property's type contains an annotation or a function type, unless both
are written the same, because annotations such as `@UnsafeVariance` or `@ExtensionFunctionType` are part of the type
there and the formatter can't tell whether they match. A parameter annotation is not part of the type, so
`set(@Ann value: Int)` becomes `set(@Ann value)`.

A getter's type goes only when it is written exactly like the property's declared type. A getter type written
differently stays, because it is the expected type of the getter's body: with `typealias Ext = String.() -> Int`,
`get(): Ext = { length }` gives the lambda a receiver, so `length` is the string's length. A typed getter on a
property without a declared type stays too, because there it declares the property's type: `val untyped get(): Int = 3`.
A type with a comment in the removed text stays, so no comment is lost.

### `redundantAccessor`

Removes a getter or setter that does exactly what the default one does: `get() = field`, `get() { return field }` and
`set(value) { field = value }`, with any parameter name, and a bare `get` or `set` without annotations or modifiers,
which is the default accessor itself. An accessor with annotations or modifiers keeps them as a bare `get` or `set`.

```kotlin
var count = 0                            →    var count = 0
  get() = field
  set(value) { field = value }

lateinit var name: String                →    lateinit var name: String
  set

var guarded = 0                          →    var guarded = 0
  private set(value) { field = value }          private set

var injected = 0                         →    var injected = 0
  @Inject set(value) { field = value }          @Inject
                                                set
```

A bare accessor goes from every kind of property: `val` and `var`, `lateinit`, `abstract`, extension and delegated
properties, properties without an initializer and members of interfaces and `expect` classes. The compiler treats it as
no accessor at all, so a `val` with a bare getter is still smart cast, and the diagnostics and bytecode stay the same.
Only the guards below that are about tokens apply to it: a comment in the removed text, a script statement that would
join the property, and a property that a bare accessor makes an error, where removing it would hide the error: a
`const` or `@JvmField` property, one with an explicit backing field, a setter of a `val`, and a local property, where a
`get` or `set` on the next line is not an accessor at all. A bare accessor with any annotation or modifier stays, as in
`private set`, `@Inject set`, `inline get` and `external get`.

Removing a default accessor changes nothing a program can observe, except through reflection on the accessor methods of
private properties and private accessors, which the compiler only generates for accessors that are written out.

The getter of a `val` stays. A `val` with a getter of its own can't be smart cast, and without it it can, so calls on
it could resolve differently: after `if (value is String)`, `f(value)` would call `f(String)` instead of `f(Any)`. An
`open` or overriding `val` in an `open`, `abstract` or `sealed` class loses its getter, because it can't be smart cast
either way. A `var` property is never smart cast, so its getter goes.

```kotlin
val constant: Any = "x"     // could be smart cast without its getter
  get() = field
var getterTyped = 0         // the getter's type is not written like the property's
  get(): Int = field
var uninitialized: Int      // the setter makes the missing initializer an error, which removing it would hide
  set(value) { field = value }
```

The rule also leaves alone accessors it can't tell are defaults, and those whose removal could hide an error or join
code:

- Bodies that only look like the default, such as `field += value`, `this.field = value`, `` `field` = value `` and
  `return@get field`, and setters whose parameter is called `field`, has annotations, or has a type that keeps it in
  [`redundantAccessorType`](#redundantaccessortype).
- Extension, `lateinit`, `const`, `abstract`, `expect`, `external` and `inline` properties, properties with `@JvmField`
  or an explicit backing field, local properties, and members of interfaces and of `expect` and `external` classes.
  In all of these an accessor that uses `field` is already an error or means something else.
- A setter of a `val`, which is an error that removing it would hide.
- `inline` and `external` accessors, and accessors with a contract.
- A comment in the removed text, so no comment is lost.
- A property that would join the next statement once the accessor is gone, which only happens in scripts: a statement
  starting with `(`, `{`, `[`, `++` or `--`, or with `get` or `set`, which would become the property's accessor.

### `redundantAnyBound`

Removes an `Any?` upper bound from a type parameter, the bound every type parameter has anyway. It goes from the
parameter itself and from a `where` clause, and a `where` clause left empty goes with it. Type parameters of classes,
interfaces, type aliases, functions and properties are all covered.

```kotlin
class Box<T : Any?>                               →    class Box<T>
fun <T> copy(from: T) where T : Any? { … }        →    fun <T> copy(from: T) { … }
class Cache<K, V> where K : Any?, V : Ref         →    class Cache<K, V> where V : Ref
```

`kotlin.Any?` and `(Any?)` count too. `T : Any` stays, because it makes the parameter non-nullable. An `Any?` next to
another bound on the same parameter stays, inline or in the `where` clause, as in `fun <T : Any?> f() where T : Ref`:
removing it changes the compiled signature, because the first bound decides the erased type, and adds a null check.

The rule also leaves alone:

- An annotated bound, such as `T : @Ann Any?`, and a bound with a comment in the removed text, so no comment is lost.
- Files that declare a class, object, type alias or type parameter named `Any`, or import another `Any`, where `Any?`
  may not mean `kotlin.Any?`. `kotlin.Any?` still goes there, unless the file shadows `kotlin` the same way.
- A `where` clause that ends a class without a body when what follows would join the class without it: a secondary
  constructor on the next line, which would become the class's primary constructor, a companion block, or a script
  statement.

### `emptyAnnotationParentheses`

Removes the empty `()` after an annotation, which passes no arguments either way. Use-site targets, file annotations
and annotations in `@[…]` lists are covered too.

```kotlin
@get:Rule()                                  →    @get:Rule
class Service @Inject() constructor()        →    class Service @Inject constructor()
fun show(content: @Composable() () -> Unit)  →    fun show(content: @Composable () -> Unit)
@[Marker() Other()] fun list()               →    @[Marker Other] fun list()
```

The parentheses stay when `(` follows, unless it starts a function type as above. Without them, the parenthesized
code would become the annotation's arguments: `class Holder @Ann() (val x: Int)`, `@Ann() (x + y)` as a statement and
`@Ann() (Int)?` keep theirs. They also stay before `!`, because `@Ann !flag` doesn't parse, before `<`, `.` and `?.`,
which could continue the annotation's name, and when they contain a comment, so no comment is lost.

### `numberLiteralCase`

Writes the letters of number literals in lower case where their case means nothing: the `0x` and `0b` prefixes, the
exponent `e`, and the `f` and `u` suffixes.

```kotlin
0XFF       →    0xFF
0B1010     →    0b1010
1.5E-3F    →    1.5e-3f
32UL       →    32uL
```

Hex digits, underscores and `L` are never changed, so `0XAbCd_Ef01L` becomes `0xAbCd_Ef01L`. The case of hex digits
is a choice the formatter leaves to the code, and Kotlin only accepts `L` in upper case, because `l` looks like `1`.
Only number literals change: text that looks like one in a string, a comment or a name, as in `"1.0F"` or `x1F`, stays.
A literal in a string template's `${…}` is code and changes.

### `redundantPublic`

Removes the `public` modifier where it is the default: on top-level and member classes, objects, interfaces, functions,
properties and type aliases, on constructors, on `val` and `var` constructor parameters, and on accessors of public
properties. A bare `public get` or `public set` goes as a whole, like the bare accessors
[`redundantAccessor`](#redundantaccessor) removes. A primary constructor left without modifiers then loses its
`constructor` keyword, and an empty one goes entirely.

```kotlin
public class Plain public constructor()              →    class Plain

public class Repository @Inject public constructor(  →    class Repository @Inject constructor(
  public val db: Database,                                  val db: Database,
  public val cache: Cache                                   val cache: Cache
)                                                         )

public var count: Int = 0                            →    var count = 0
  public set
```

It runs only when `explicitApi` is off. Explicit API mode requires every public declaration to say
`public`, so with it on, which is the default, the rule doesn't run. Without explicit API mode
[`redundantType`](#redundanttype) also removes the types of public declarations, as in `count` above.

The rule leaves alone:

- `public` next to `override`. An override inherits the visibility of what it overrides, so `public override` can
  widen a `protected` member, and `public` there is not the default. The accessors of an `override` property keep
  theirs too, unless the property itself says `public`.
- Constructors of `sealed` and `enum` classes, which are not public by default.
- Modifier lists that also hold `private`, `protected` or `internal`, local declarations and enum entries.
- A bare `public get` or `public set` whose removal [`redundantAccessor`](#redundantaccessor) would refuse, such as one
  on a `const` property or before a script statement that would join the property.

A comment right after `public` stays and takes its place. On a declaration or an accessor it goes on its own line, so
it doesn't join the line before it. Before a constructor parameter, an inline `/* … */` stays inline and a `//`
comment goes on its own line above the parameter. Whether `public` started a line doesn't matter, and blank lines
between the comment and the declaration go, as they did inside the declaration. Before a primary constructor's
`constructor` keyword an inline comment stays inline, while `public` stays when a `//` comment or a block comment that
ends its line follows it, because a class header with such a comment before `constructor` is still copied through
(see [Unsupported nodes](#unsupported-nodes)).

```kotlin
public /* experimental */ fun preview() {}          →    /* experimental */
                                                           fun preview() {}
class Token public /* for tests */ constructor()    →    class Token /* for tests */ constructor()
```

## Layout

### Principles

Every layout decision aims for code that is easy to read, and is judged by two principles:

- **Read down, not across.** It should be possible to follow code by reading down the page instead of scanning
  along a line, so each step starts its own line.
- **Line up what belongs together.** Things that go together, such as the calls in a chain, the operands of an
  operator or the arguments of a call, start at the same column. When they don't line up, the code looks off.

### Blank lines and bodies

- `package` and the import block are each followed by a blank line.
- Consecutive blank lines collapse to one. Blank lines right after `{` and right before `}` are removed.
- Declarations are separated by a blank line unless both are properties, destructuring declarations or type aliases.
  Otherwise, a blank line is kept only where the input had one. A comment directly above a declaration stays attached
  to it, so the blank line goes above the comment.
- A companion block, `companion { … }`, is laid out like a companion object.
- A body with statements always spans lines. An empty body is `{}`.

```kotlin
class Service {
  val a = 1
  val b = 2

  fun one(): Int = 1

  fun empty() {}
}
```

### Annotations

Declaration annotations each go on their own line, including those on property accessors. An annotation on a primary
constructor stays inline, and so can one on a [parameter](#parameter-lists). An annotation's arguments are laid out like
a call's argument list, including the break for more than one named argument. A bracketed group keeps its brackets, with
one space between its annotations: `@get:[Rule Named("x")]`. Collection literals such as `[A::class, B::class]` break
like argument lists when they don't fit. Spacing is fixed: `@field:JvmField`, `@Named("id")`.

```kotlin
@Suppress("unused")
data class User @Inject constructor(@Named("id") val id: Long)

@Warmup(
  iterations = 5,
  time = 1,
  timeUnit = TimeUnit.SECONDS
)
@Index(value = "lookup")
class Benchmark

@Module(
  includes = [ProductsBindingsModule::class, UserModule::class, SomeOtherModule::class],
  subcomponents = [ProductScanComp::class, ProductEditComp::class, ProductDetailsComp::class]
)
class Modules
```

An annotated statement puts each annotation on its own line, like a declaration, whichever way it was written. A `//`
comment after an annotation stays there unless the line overflows, then it moves above the annotation. An annotation
that starts an expression body or initializer also gets its own line, on the line after `=` at the continuation indent.
So does the value after a `//` comment that follows `=`, whether the comment stays at the end of the `=` line or sits on
its own line above the value. An inline `/* … */` after `=` keeps the value on its line.
Anywhere else, such as an operand, an argument, an assigned value, a delegate, a `when` branch or an `if` branch without
braces, the annotation stays inline. `@Suppress("x") a = b` stays inline too, because there it applies only to `a`, and
a line break would make it apply to the whole assignment.

```kotlin
override fun get(key: Key) =
    @Suppress("UNCHECKED_CAST")
    if (this.key == key) this as E else null

fun statements() {
  // do not remove the INVISIBLE_REFERENCE suppression: required in K2
  @Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
  run {
    ensurePlatformExceptionHandlerLoaded(ExceptionCollector)
  }
  val read = selected ?: @Suppress("UNCHECKED_CAST") (parameter.read as (Statement) -> T)
}
```

File annotations go one per line, followed by a blank line, and their arguments break like an argument list. Blank
lines between them are kept, capped at one. Comments stay where they are.

```kotlin
@file:JvmMultifileClass
@file:JvmName("FlowKt")
@file:Suppress("UNCHECKED_CAST") // KT-32203

package kotlinx.coroutines.flow
```

### Parameter lists

This applies to functions and to primary and secondary constructors. A broken list puts every parameter on its own
line, with `)` on its own line. A list breaks when it doesn't fit, or when it has two or more parameters and at least
one of them declares more than a name and a type: a default value, an annotation, `val`/`var`, `vararg` or a function
type. Plain `name: Type` parameters read fine inline; defaults, annotations, properties and lambdas are what make a
list hard to scan.

```kotlin
fun sum(a: Int, b: Int) = a + b

fun short(
  a: Int,
  b: String = "x"
) {}

class Point(
  val x: Int,
  val y: Int
)

fun retry(
  times: Int,
  block: () -> Unit
) {}
```

The cases of a sealed type read as one list, so they share one shape: as soon as the constructor parameters of one case
break, for any reason, those of every case do, a single parameter included. A case is a class that names the sealed
class or interface as a supertype in the same file, nested in it or not. Classes that only sit next to each other don't
affect each other.

```kotlin
sealed interface TodoDialog {
  data class EditItem(
    val list: TodoList,
    val item: TodoItem? = null
  ) : TodoDialog

  data class DeleteList(
    val list: TodoList
  ) : TodoDialog
}

sealed interface Selection {
  data class Lists(val lists: List<TodoList>) : Selection

  data class Items(val items: List<TodoItem>) : Selection
}
```

Annotations on parameters stay inline while each parameter has at most one and fits on a line with it. Otherwise every
annotation in the list goes on its own line above its parameter, so annotated parameters in one list all read the same
way. That happens as soon as one parameter in the list

- has two or more annotations, counting those inside a bracketed group one by one, even when the list would fit on one
  line,
- has an annotation whose arguments always break, such as one with more than one named argument,
- has a comment after its annotation, which then goes where it does [in a declaration](#comments), or
- doesn't fit on one line together with its annotation and the comments on that line, measured up to a line break its
  default value always has.

This holds for functions, anonymous functions and constructors. Annotations on the parameters of a setter, a `catch`, a
function type or a context parameter list always stay inline.

```kotlin
data class RowId(@Id val value: Long)

data class Article(
  @Id val id: String,
  @Column(handleRecursively = false) val account: Account,
  val value: String
)

data class CustomColumnEntity(
  @Id
  @Column("_id")
  var id: Long? = null,
  @Column("stored_value")
  val value: String
)

data class CascadingNote(
  @Id
  val id: Long? = null,
  val text: String,
  @Column(
    handleRecursively = false,
    onDeleteCascade = true
  )
  val entity: Entity
)
```

A function's parameters break whenever its signature, up to and including the `{` of a block body or the `=` of an
expression body, is longer than 65 characters, not counting indentation, even when the whole line fits. A block body
and an expression body follow the same rule, so a signature reads the same whatever its body is. With a shorter
signature, the parameters break before the call its expression body starts with, and before other bodies that span
lines:

- **Call body.** When that call's arguments or trailing lambda, laid out flat up to the lambda's first statement,
  wouldn't fit on the signature line, the parameter list breaks first, and the call then breaks only if it still
  doesn't fit after `)`. This only happens when the signature line up to and including the call's `(` or `{` is longer
  than 65 characters, not counting indentation, so short signatures stay whole.
- **Chain body.** When the expression body is a chain that puts every link on its own line, the parameters break
  whenever its first line, up to the end of the receiver, is longer than 65 characters. A chain body that breaks only
  because it doesn't fit on the signature line follows the same rule when its receiver fits on that line: the
  parameter list breaks first, and the chain then follows its own rules after `)`.
- **Wrapped body.** A call or chain body wrapped in `as`, `as?` or a final `!!` follows the rule of the call or chain
  it wraps, so `= repository.loadProfile(identifier, forceRefresh) as T` breaks the parameters exactly where the call
  alone would. A parenthesized body, such as `(x.y() as T)!!`, is not unwrapped.
- **Body that always breaks.** A function with a `when` or `try` expression body breaks its parameters whenever its
  first line, up to and including `{`, is longer than 65 characters. The same goes for a chain whose receiver always
  spans lines: a `when` or `try`, an `if` with block branches, an object literal, or a call whose trailing lambda
  always breaks, such as `flow {` with a body that does work. Only the first line up to and including the receiver's
  `{` counts, whatever links follow the `}`. A call body follows the same rule when its arguments always break, such
  as more than one named argument, or when its trailing lambda always breaks: the first line counts up to and
  including that `(` or `{`.
- **Measuring the first line.** Each of these counts the first line as it is printed with the parameters on it,
  including the `(` or `{` it ends with, so a `when` body, a call with arguments and a call with a trailing lambda all
  keep their parameters on a first line of 65 characters and break them on one of 66.
- **Operator body.** An expression body that is an operator expression, such as `==`, `&&` or `?:`, has no rule of its
  own: its parameters break only by the signature rule. An `&&` or `||` body of a function whose parameters break
  then breaks after every `&&` and `||`.
- **Body that still doesn't fit.** A call that still doesn't fit on the `=` line up to its `(` or `{`, or a lambda up
  to its `->`, because the function has no parameters to break or the line is too long even after `)`, moves to the
  next line at the continuation indent, like a [property initializer](#properties).
- **Type parameters** stay on one line when that makes it fit.

```kotlin
public override fun matchesSafely(
  textView: TextInputLayout
): Boolean = stringMatcher.matches(textView.error.toString())

fun subscribe(
  input: Input,
  observer: Observer
): Disposable = invoke(input)
  .subscribeWith(observer)

fun configuredTimeoutMillis(
  configuration: Configuration,
  fallback: Long
): Long = Companion.defaultConfiguration.timeouts.network.timeoutMillis

internal fun CoroutineContext.inTransactionOf(
  connection: DbConnection
) = ReactiveAdapterSupport.installedTransactionOwner(connection) != null &&
    transactionOwnerOf(connection) != null

override fun areContentsTheSame(
  oldItemPosition: Int,
  newItemPosition: Int
): Boolean = old[oldItemPosition] == new[newItemPosition]

override fun dispatchYield(
  context: CoroutineContext,
  block: Runnable
) {
  dispatch(context, block)
}

fun executeWithInsertFallbackConflictAndDefaultAlgorithmThrowsConstraintFailureAndRestoresSnapshot() =
    assertInsertConflict(
      modelCase = modelCase,
      terminal = EXECUTE
    )

fun structure(
  parentColumns: List<ColumnStructure>,
  childParent: ColumnStructure
) = DatabaseStructure(parentColumns.map(ColumnStructure::table), childParent)

fun observed(
  table: Table<*>,
  tables: Array<out Table<*>>
) = copy(
  tables = tables,
  primary = table
)

fun readerConnections(count: Int) = apply {
  require(count >= 0) { "Reader connection count cannot be negative: $count" }
  readerConnections = count
}
```

A `where` clause goes after the return type, on the signature line when it fits there up to the body's `{` or `=`.
Otherwise it goes to its own line at the continuation indent. For the parameter rules above, the clause is part of the
signature line: the parameters break when the line with the clause is too long, and the clause then stays after `)`
when it fits there, `): String where T : Comparable<T> {`. When the function has no parameters to break, or the
clause doesn't fit even after `)`, it goes to its own line.

A clause with two or more constraints stays on one line only when the whole signature is on one line, as in
`fun <T> copy(from: T, to: T) where T : Closeable, T : Flushable {`. Once the signature spans lines, for any reason,
every constraint after the first starts its own line, aligned under the first one after `where `. That happens when
the parameters break, for any of the reasons above, when the clause moves to its own line, when the type parameter
list breaks, and when anything else in the signature breaks, such as the arguments of an annotation on the receiver
type. Annotations and a context parameter list on their own lines above the function are not part of the signature.
The column follows the text before it, so after `): String where ` the constraints line up further right than after
`) where `. A single constraint stays on the clause's line either way.

Aligned this way, the clause stays on the signature's last line only when every constraint fits on its own line at
that column, the last one together with the body's `{` or `=` and what follows up to where the body can first break.
Otherwise it goes to its own line at the continuation indent, with the constraints aligned after `where `, and only a
constraint that doesn't fit even there breaks its type arguments. When the column on the signature's line is no further
right than on a line of its own, as after `) where `, moving gives the constraints no more room, so the clause stays
whenever its first line fits.

The type parameter list breaks only as a last resort, and it measures the clause as one line when it decides. Once it
breaks, the clause stays after `>` and the rest of the signature when it fits there, and the parameters then measure
only its first line, since the other constraints start lines of their own.

```kotlin
fun <T> describeAccountState(
  identifier: T,
  forceRefresh: Boolean,
  timeoutMillis: Long
): String where T : Comparable<T> = repository.loadProfile(identifier, forceRefresh, timeoutMillis)

fun <T> describe(
  identifier: T,
  forceRefresh: Boolean = false
): String where T : Comparable<T>,
                T : CharSequence {
  load()
}

private fun <T> ThreadSafeHeap<T>.none(
  predicate: (T) -> Boolean
) where T : ThreadSafeHeapNode,
        T : Comparable<T> = find(predicate) == null

fun <T, TFirstVeryLongTypeParameterName> describe(
  identifier: T,
  forceRefresh: Boolean
): DescribedAccountState<String>
    where T : Any,
          TFirstVeryLongTypeParameterName : Collection<TThirdVeryLongTypeParameterNameLonger> {
  load()
}

fun <T> describeAccountStateForUserWithAVeryLongName(): String
    where T : Comparable<T>,
          T : CharSequence,
          T : Serializable {
  load()
}

fun <
  TFirstVeryLongTypeParameterName,
  TSecondVeryLongTypeParameterName,
  TThirdVeryLongTypeParameterName,
  TFourthParameter
> load() where TFirstVeryLongTypeParameterName : Closeable,
               TFourthParameter : Flushable {
  foo()
}
```

Comments between constraints are placed as in other lists (see [Comments](#comments)), and their text is untouched. A
comment after a comma that ends its line, such as a `//` comment, puts every constraint on its own line, aligned as
usual, but doesn't break the parameters by itself. One on a line of its own stays there, above the next constraint. A
`/* … */` followed by the next constraint on its line stays in front of that constraint, and an inline one before a
comma stays after its constraint. Neither forces a break, so the clause breaks exactly as it would without them. A
`/* … */` between `where` and the first constraint stays inline, and the other constraints then line up under the
first constraint, after the comment. Other comments still leave code copied through: any other comment before a comma
leaves the constraints copied through, a comment inside a constraint leaves that constraint copied through, and any
comment other than an inline `/* … */` between `where` and the first constraint, or after the last one, leaves the
whole declaration copied through.

```kotlin
fun <T> load(
  identifier: T,
  refresh: Boolean = false
) where T : Comparable<T>, // Ordered.
        T : CharSequence {
  foo()
}

fun <T> copy(from: T, to: T) where T : Closeable, // Closed after copying.
                                   T : Flushable {
  foo()
}
```

A class header follows the same rule: two or more constraints share a line only when the whole header is on one line,
as in `class Box<T>(first: T) : Base(first) where T : Comparable<T>, T : CharSequence`. Once the header spans lines,
for any reason, every constraint after the first starts its own line, aligned under the first one after `where `.
Annotations and a context parameter list on their own lines above the class are not part of the header. When the type
parameter list breaks, as a last resort, the clause stays after `>` and the supertypes when it fits there.
The same goes for anything else in the header that breaks, such as the arguments of an annotation on the primary
constructor or of a delegate after `by`: the clause stays after what ends the header's last line. When the primary
constructor's parameters break, the clause stays after `)`, or after a single supertype on the `)` line. When a
supertype's arguments break, it stays after their `)`, or after the supertypes that follow on that line. Unlike a
function's, a class's parameter list doesn't count the clause when it decides whether to break, and neither does a
supertype's argument list, so a class header that doesn't fit moves the clause to its own line first. When the
supertype list breaks, with or without a primary constructor, the clause doesn't hang off the last supertype: it goes on
its own line at the continuation indent. Wherever the clause would stay on the header's last line, it stays only when
every constraint fits there at the aligned column, as for functions, and otherwise goes on its own line. A class body's
`{` follows the last constraint.

```kotlin
class Registry<
  TFirstVeryLongTypeParameterName,
  TSecondVeryLongTypeParameterName,
  TThirdVeryLongTypeParameterName
> : Base where TFirstVeryLongTypeParameterName : Comparable<TFirstVeryLongTypeParameterName>,
               TThirdVeryLongTypeParameterName : CharSequence {
  fun register() {}
}

class InjectedCache<T> @Inject(
  firstVeryLongArgumentName = 1,
  secondVeryLongArgumentName = 2,
  third = 3
) constructor(first: T) : Base where T : Comparable<T>,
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

class OneSupertype<T>(
  val first: T,
  val second: T
) : Base(first) where T : Comparable<T>,
                      T : CharSequence {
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

class Boxes<T>(
  val first: T,
  val second: T
) : Base(first),
    Closeable
    where T : Comparable<T>,
          T : CharSequence

class NoConstructor<T> : FirstVeryLongInterfaceName<T>,
    SecondVeryLongInterfaceName,
    ThirdVeryLongInterfaceName,
    FourthInterfaceName
    where T : Comparable<T>,
          T : CharSequence {
  fun register() {}
}
```

A context parameter list goes on its own line above the declaration, like an annotation, for functions, properties,
classes and constructors. It is laid out item by item with fixed spacing, `context(logger: Logger, scope: Scope)`, and
older context receivers the same way, `context(Logger, Scope)`, with their types laid out like any other type. It
breaks only when it doesn't fit, with every item on its own line and `)` on its own line. Unlike a parameter list it
has no forced break, because its items are only names and types. Comments inside it are placed as in any other list.
In a function type, `context(Logger) (Int) -> Unit`, it stays on the type's line and breaks only as a last resort, like
type arguments.

```kotlin
context(
  firstVeryLongContextParameterName: FirstVeryLongContextType<WithTypeArgument>,
  secondContext: SecondVeryLongType
)
fun long() {}
```

Trailing commas follow `trailingCommas`, the same way in every list the formatter lays out: with it, a
broken list ends with a comma, unless a `//` comment is part of its last item, as in `fun() {} // comment`; without it,
no list does. A list on one line never has one. The input's trailing
commas are ignored, so they never decide whether a list breaks. The tree comparison ignores trailing commas for this
reason. Lists that are still copied through keep the input's comma until they get a layout.

### Enums

Entries go one per line, however short the enum is. A `;` stays on the last entry's line, and members always follow
after a blank line. An enum with members but no entries starts with its `;` on a line of its own, followed by the same
blank line. Blank lines between entries are kept where the input has them, capped at one, and never added, even
around entries that span lines.

Arguments break like any other argument list, one entry at a time. A lambda argument can't become a trailing lambda,
because `FORK_JOIN { … }` would declare an entry body, so it's laid out like any other argument. An entry body breaks
like any class body, and annotations go on their own line. Trailing commas follow `trailingCommas`, and when it's on a
`;` moves to its own line. A `//` comment before an entry's comma leaves the whole body copied through.

```kotlin
enum class Names {
  FIRST,
  SECOND
}

enum class Mode(val s: String) {
  FIRST("awaitFirst"),
  SINGLE_OR_DEFAULT("awaitSingleOrDefault");

  override fun toString(): String = s
}

enum class Ctx {
  MAIN {
    override fun invoke(context: CoroutineContext): CoroutineContext = context.minusKey(Job)
  },
  DEFAULT {
    override fun invoke(context: CoroutineContext): CoroutineContext = Dispatchers.Default
  };

  abstract operator fun invoke(context: CoroutineContext): CoroutineContext
}

enum class Creator(val create: (Int) -> Dispatcher) {
  SHORT({ 100 }),
  FORK_JOIN(
    { parallelism ->
      ForkJoinPool(parallelism)
        .asCoroutineDispatcher()
    }
  )
}
```

### Class headers

A broken supertype list keeps the first supertype on the header's last line and puts each of the rest on its own line at
the continuation indent. With a primary constructor that has parameters, the supertypes break exactly when the parameter
list breaks, so the later supertypes line up under the first one after `) : `. Without one, or with an empty `()`, they
break when they don't fit. A supertype's constructor arguments and function types break only as a last resort, after the
parameter list and type parameters, and a broken argument list ends with `)` at the start of the supertype's line.
The supertype's own type arguments break later still: they stay on one line while the supertype fits up to its `(`, so
its constructor arguments break first. Delegation is `Type by expression`.

```kotlin
class Repository(
  private val database: Database,
  private val cache: Cache
) : BaseRepository(database),
    Closeable,
    Flushable {
  fun flush() {}
}

class Small(val id: Long) : Base(id), Closeable

object Registry : FirstVeryLongInterfaceName,
    SecondVeryLongInterfaceName,
    ThirdVeryLongInterfaceName,
    FourthInterfaceName {
  fun register() {}
}

class NewNodeAction : NodeAction(
  title = "Node",
  description = "Creates new node skeleton structure",
  icon = AllIcons.Nodes.Project
) {
  fun run() = Unit
}

class FormatOnSaveInfo(
  context: ActionOnSaveContext
) : ActionOnSaveBackedByOwnConfigurable<KotlinformatConfigurable>(
  context,
  CONFIGURABLE_ID,
  KotlinformatConfigurable::class.java
) {
  fun run() = Unit
}
```

A constructor class whose header doesn't fit breaks its parameter list first, even if the parameters alone would fit
on one line.

A supertype list with comments between its entries always breaks. A comment after a comma stays at the end of that
line, an inline `/* … */` stays in front of its supertype, and a comment on its own line stays on its own line above
the supertype it explains. A comment before a comma leaves the list copied through.

A secondary constructor's `: this(…)` or `: super(…)` call is laid out like a supertype's constructor call: its
arguments break only as a last resort, after the parameter list, unless they always break, such as more than one
named argument.

```kotlin
constructor(name: String) : this(
  identity = Identity(name),
  encoding = Encoding.Default
)

constructor(
  testTimeoutMs: Long,
  cancelOnTimeout: Boolean = false
) : this(testTimeoutMs, cancelOnTimeout, true)
```

### Properties

The getter of a computed `val` stays on the property's line when it is the only accessor, has an expression body and
no modifiers or comments before it, and its first line fits there. Its continuation lines indent under the property.
A getter whose value is a [`?:` after a call](#elvis) moves to its own line when the property's line would hold more
than 65 characters. Otherwise accessors
and explicit backing fields go on their own lines, indented under the property, and accessor bodies are laid out like
function bodies. A backing field's initializer is laid out like a property's. A `//` comment at the end of the
property's line stays there, and a comment on its own line before an accessor stays on its own line, indented like
the accessor.

```kotlin
val context: CoroutineContext? // Can be null.
  // Used by the debugger via reflection.
  get() = _context.get()
```

A destructuring declaration is laid out like a property: its entries stay on one line, as `val (first, second) =`,
and its value follows the same rules as a property initializer.

Destructuring with square brackets (`val [first, second] = pair`) or with entries that have their own `val`, `var` or
`=` (`(val first = name) = person`), which Kotlin parses as experimental syntax, has no layout yet and is copied
through, both as a declaration and as a loop or lambda parameter (see [Unsupported nodes](#unsupported-nodes)).

In class bodies and files, a property that always spans lines gets a blank line before and after it. That covers
accessors on their own lines, backing fields, and bodies that always break, such as chains with several calls.
Single-line properties stay grouped. A property that breaks only because it is too long is not separated: line
breaks forced by width are decided while printing, after blank lines are placed.

```kotlin
class Environment {
  val name: String = ""
  val isSubmodule get() = !submoduleName.isNullOrEmpty()

  val activeNames: List<String> get() = users
    .filter { it.active }
    .map(User::name)

  val summary
    get() = "Environment $name with ${submoduleDatabases.size} submodules and ${transformerElements.size} transformers"

  var label: String = ""
    set(value) {
      field = value.trim()
    }

  val items: List<String>
    field = mutableListOf()

  val lazyValue by lazy {
    compute()
  }
}
```

A property initializer that is a call stays on the `=` line when the call up to its `(` or `{` fits there. Otherwise it
moves to the next line at the continuation indent, so a long declared type doesn't push the call's type arguments or
arguments apart. A lambda does the same, measured up to its `->`, since its parameters never break. The move is a last
resort: when a list earlier on the line, such as the arguments of a call whose trailing lambda starts with the property,
measures whether it fits, it counts as staying on the `=` line, so that list breaks first.

```kotlin
val registry: MutableMap<Class<out ViewModel>, Provider<ViewModel>> =
    mutableMapOf<Class<out ViewModel>, Provider<ViewModel>>()

private val onSelectCancellationUnlockConstructor: OnCancellationConstructor =
    { _: SelectInstance<*>, owner: Any?, _: Any? ->
      { _, _, _ ->
        unlock(owner)
      }
    }
```

### Types

Types are laid out wherever they appear in declarations and calls: declared and return types, receivers, type arguments,
type parameters, `where` constraints, function types and type aliases. Spacing is fixed: `Map<K, V>`, `<T : Any>`,
`where T : Comparable<T>`, `T & Any`, `User | NotFound`, `(Int) -> Unit`, `suspend String.(Int) -> Unit` and
`(() -> Unit)?`.

Type argument and type parameter lists break like argument lists, one item per line with `>` on its own line, but only
as a last resort: anything that comes before them on the line, such as a parameter list, measures them as flat and
breaks first. A return type also stays flat unless its function's parameter list breaks. Lambda parameter types never
break. Function type parameter lists break like parameter lists when they don't fit, without the forced break for
plain parameters' defaults or function types. A function type's return type that is itself a function type breaks
only as a last resort, so the outer parameters break first.

A type alias of a function type with parameters keeps the type on the `=` line and breaks its parameters. Any other
type alias that doesn't fit breaks after `=` at the continuation indent. A `where` clause that doesn't fit moves to
its own line at the continuation indent, with every constraint after the first on its own line, aligned under the
first. A property's clause follows the rule for functions and classes: two or more constraints share a line only when
the property is on one line up to the end of the clause, and the clause stays after a broken type parameter list only
when every constraint fits there at the aligned column.

```kotlin
fun <T> UseCase<Flowable<T>>.subscribe(
  subscriber: DisposableSubscriber<T>
): Disposable = invoke().subscribeWith(subscriber)

fun interface Reducer<
  State : Any,
  Event : Any,
  Effect : Any,
  Dependencies : ReducerDependencies,
  Output : ReducerOutput<State, Effect>
> {
  fun reduce(state: State, event: Event): Output
}

fun subscribe(
  onEvent: suspend (
    event: LifecycleEvent,
    owner: LifecycleOwner,
    previousState: Lifecycle.State,
    nextState: Lifecycle.State
  ) -> Unit
) = Unit

private typealias BooleanOperator = (
  SqlExpression<Boolean, *, *>,
  SqlExpression<Boolean, *, *>
) -> SqlExpression<Boolean, SqlNullable, Boolean?>

typealias NodeFlowWithFallbackFromRoot<MainFlowInput, FallbackFlowInput, MainFlowEndNode> =
    NodeFlowWithFallback<RootNode, MainFlowInput, FallbackFlowInput, MainFlowEndNode>

val <
  TFirstVeryLongTypeParameterName,
  TSecondVeryLongTypeParameterName,
  TThirdVeryLongTypeParameterName
> TFirstVeryLongTypeParameterName.name: Int
    where TFirstVeryLongTypeParameterName : Any,
          TSecondVeryLongTypeParameterName : Comparable<TSecondVeryLongTypeParameterNameLongerAndLongerAndLonger>
  get() = size

private interface StackTraceRecoverableWithTypeBounds<E>
    where E : Throwable,
          E : StackTraceRecoverableWithTypeBounds<E>,
          E : Comparable<E> {
  fun copy(): E?
}
```

### Small expressions

References, unary operators, indexing and type checks have fixed spacing and never break on their own: `Foo::class`,
`::println`, `String?::length`, `!flag`, `-x`, `x!!`, `i++`, `--j`, `matrix[1, 2]`, `x as String?`, `x as? List<*>` and
`x !is Int`. `-` and `+` keep a space before an operand that starts with the same sign, so `- -x` doesn't become
`--x`. Two `!` need none, because `!!x` and `! !x` parse the same: both become `!!x`, and `!!(a == b)` stays as it is.
Indices break like an argument list when they don't fit. An object literal is laid out like an object declaration:
`object : Adapter<Entity>() {`, with its members as in a class body. When its supertypes don't fit, they all go on their
own lines after `object :`, at the continuation indent, and the body keeps its normal indentation.

```kotlin
val adapter: EntityDefaultIdentityAdapter<TestEntity> = object :
    EntityDefaultIdentityAdapter<TestEntity> by TestAdapter(),
    EntityGeneratedIdAdapter<TestEntity> {
  override fun assignGeneratedId(entity: TestEntity, rowId: Long) {
    entity.generatedRowId = rowId
  }
}
```

### Argument lists

A call stays on one line when it fits. Otherwise every argument goes on its own line, with `)` on its own line. With
`namedArgumentsOnSeparateLines` (on by default), a call with more than one named argument always breaks.
So does a call with a named argument whose value is a call with a named argument of its own, as in
`copy(config = FormatConfig(maxLineLength = 100))`. When that value is the outer call's only argument, the inner call
breaks too, so the two read as one nested structure. Next to other arguments the inner call keeps its line:
`key = keyColumn(sqlType = "INTEGER"),`.
A call with two or more arguments, not counting a trailing lambda, also breaks when it is longer than 65 characters
from its name through `)`, so `mapOf(…)` with two long pairs or `Files.move(…)` with four arguments puts each
argument on its own line even when the line fits. A receiver and whatever comes before the call on the line don't
count, so `nodes[i] = setLinkToPrevious(nodes[i], previous)` keeps its line. Such a call always breaks, like one with
more than one named argument, so what encloses it breaks too: `assertThat(listOf(…))` puts `listOf(` on its own
line, a condition opens its parentheses, and an `if` expression gets braces. A chain link that makes such a call
keeps the exception for links that always break, so `assertThat(rows).isEqualTo(` stays together.
The measure doesn't depend on the line limit. Under a narrow limit these calls break anyway, and only the links
around them change.
A call whose arguments hold a call with two or more arguments breaks the same way when it is longer than 60
characters from its name through `)`, so `StrongComponentsFinder(listOf(third, first, …))` puts `listOf(…)` on its
own line. Calls inside lambdas, object literals and string templates don't count, and nesting alone doesn't break a
shorter call, so `check(queue.addLast(Item(producer, index++)))` keeps its line. When the call's only argument is
such a call and one of that call's arguments is a call too, the inner call breaks as well:
`assertThat(listOf(result, file.readText(), formatted.readText()))` puts each element on its own line, while
`assertThat(run("--cache-dir", cacheDirectory.path, "--check", root.path))` keeps `run(…)` on one line.
A call with two or more arguments also breaks when one of them is a [very short chain](#call-chains) that starts with
a call, such as `open().isFormatted(A)`: the chain keeps its line, and each argument gets its own.
A trailing lambda stays after `)`, and its body breaks before the arguments do. Trailing commas follow
`trailingCommas`, as in parameter lists.

```kotlin
render(title = "Report")
println(a, b)
configure(
  name = "x",
  enabled = true
)
copy(
  config = config.copy(
    maxLineLength = setting.positiveNumber()
  )
)
listOf(
  known,
  open().isFormatted(A),
  open().isFormatted(B)
)
scope.launch(dispatcher, CoroutineStart.LAZY) {
  repository.refreshEverythingFromTheNetworkAndUpdateTheLocalCache(force = true)
}
```

### Call chains

A chain with two or more calls, or two or more `?.` or `|.` links, puts every link on its own line, properties
included.
So does a chain with a property after one of its calls, as in `Thread.currentThread().name`, and a chain of three or
more links with a call among them, as in `from.structure.columns.mapNotNull {` or `kotlinx.coroutines.guide.main()`.
For these two a call receiver doesn't count as a call, so `File(root, "a").path` stays on one line, and neither holds
in a condition, where call receivers don't count either: `if (!done.trySend(true).isSuccess) return` keeps its line.
A call receiver counts as a call, so `verify(disposable).dispose()` breaks before `.dispose()`, unless one of the links
always breaks, such as a block lambda: `newSingleThreadContext(name).use {` stays together. A call receiver followed
by a single link doesn't count either when the whole chain is at most 25 characters wide, the same measure that keeps
a very short [elvis](#elvis) or [`when` condition](#when) whole: `list().toSet()`, `File(it).exists()` and
`verify(mock).dispose()` stay on one line, while `Configs().configIn(workingDirectory)` breaks. Among several
arguments such a chain still puts each argument on its own line, see [argument lists](#argument-lists). The block
lambda exception doesn't
hold when a link is a call with a trailing lambda whose name is longer than 10 characters, counted without type
arguments or backticks. A long name reads as a step of its own, so `flowOf(1, 2, 3).collectLatest {` breaks before
`.collectLatest`, while `getInputStream(entry).use {` and `flowOf(1).mapIndexed {` stay together. A link that always
breaks because of its arguments, such as one with more than one named argument, keeps the exception whatever its
name: `verify(downgrader).onDowngrade(` stays together. A call receiver doesn't count in an `if`, `while` or `when`
condition or `when` subject, also as an operand of `&&`, `||`, `!` or another operator there: a condition reads as one
test, so `if (File(directory, ".git").exists()) return` and `File(directory, ".git").exists() -> null` stay on one
line. An operand of a broken
`+`, `-`, `*`, `/` or `%` whose chain starts with a call breaks every link, block lambdas included, so its links line
up with those of the other operands.
Any other chain stays on one line unless its receiver and selectors, measured up to each call's `(`, don't fit;
then it breaks the same way. A long argument list breaks inside its parentheses instead of breaking the chain. A `!!`
stays on the link it asserts, and the chain continues on the next line: `.getPackage(directory)!!` then
`.qualifiedName`.

The first link may stay on a plain name or `this` receiver when the line so far, after its indentation, is no wider
than the continuation indent and the call's arguments fit there. What counts is the whole line, not the receiver:
after `val names = ` the line is long enough to break. Operands of `&&` or `||` don't keep it when two or more of
them are chains, see [logical operators](#logical-operators).

A `super` receiver follows the same rules. At five columns it is wider than the continuation indent, so a chain that
breaks starts on the next line. Its qualifiers print without spaces, as in `super<First>.a()` and `super@Outer.b()`,
and a type argument inside one is laid out like any other type.

In `.kts` files a chain with two or more calls, or two or more `?.` links, stays on one line when its links make at
most two calls and the line holds at most 65 columns after its indentation, measured to the end of the chain or through
the `{` of a last lambda that breaks. A call receiver doesn't count toward those two. Build scripts are mostly
configuration, so `tasks.withType<Test>().configureEach {` reads best as one step. Links that make three or more calls
are a pipeline rather than a step, so they break as they do outside scripts, as does a chain past 65 columns or one
where a link before the last spans lines. A link that holds such a short
chain still counts as a link that always breaks when deciding whether a call receiver counts as a call, as it would
outside a script, so `ZipFile(jar).use { zip ->` stays together whether its body's chain breaks or not. Nothing else
differs in scripts:
every other layout rule applies, including inside their functions and classes.

```kotlin
compileSdk = libs.versions.android.compile.sdk.get().toInt()

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
}

val jarFile: File = project
  .tasks
  .named<Zip>("jar")
  .get()
  .archiveFile
  .get()
  .asFile
```

When the receiver is a call whose arguments break, or a parenthesized `&&`/`||` expression that breaks, every link
starts its own line at the column of its `)`, as in SwiftFormat. The arguments keep their normal indentation, whatever
comes before the call. A receiver's arguments don't break just because a later call's arguments do. They do break when
the chain breaks, the receiver is a call with two or more arguments, and the line up to the receiver's `)` holds more
than 65 columns after its indentation, the same measure that decides when parameters break. Unlike the rule for
[argument lists](#argument-lists), which counts only the call itself, this one counts the whole line up to `)`, since
the links line up under it. A wide `listOf(…)` then puts each element on its own line instead of leaving one wide line
above its links, while `verify(it.presenter, never())` and `walkRefs(root, false)` keep theirs. The measure doesn't
depend on the line limit, so a project with a narrow limit never sees short receivers break for this reason.

The same goes for a receiver that ends in a `}` on its own line: a call whose trailing lambda breaks, a lambda, an
object literal, or an `if`, `when` or `try` expression. Every link starts its own line at the column of the `}`, also a
single link that would fit after it and one that is a call with a block lambda: `}` above `.also {`, and `}` above
`.message`. In a script too, whatever the chain's length.

Both rules also hold when the bracket is followed on its line by one or more `!!`, an index whose brackets stay on
that line, or the `)` of parentheses around the receiver: after `}!!`, `)[0]` or `})` the links start at the column
of the first bracket, on lines of their own, as in `)!!` above `.toDomain()`. When the index breaks, its `]` starts the
last line and the links are indented as usual.

```kotlin
val names = users
  .filter { it.active }
  .map(User::name)
val title = repository
  .users
  .first()
  .name
  .orEmpty()
val label = user
  ?.profile
  ?.displayName
  ?: "unknown"
val city = user.address.city.name
it.map { it.name }
  .toList()
gateway
  .searchTransactionsForAccount(
    accountId = accountId,
    keyword = keyword
  )
  .test()
  .assertResult(QueryResult.Success)
System
  .currentTimeMillis()
  .toString()
verify(disposable)
  .dispose()
val rules = list().toSet()
newSingleThreadContext(name).use {
  testBody(it)
}
flowOf(1, 2, 3)
  .collectLatest {
    delay(it)
    emit(it)
  }
val sdk = listOf("ANDROID_HOME", "ANDROID_SDK_ROOT")
      .mapNotNull(System::getenv) +
    configuredProperties.mapNotNull { it.getProperty("sdk.dir") }
val user = findUserById(
  id = userId,
  includeDeleted = false
)
.toDomain()
.validate()
val doubled = flow {
  emit(1)
  emit(2)
}
.map { it * 2 }
.toList()
val label = when (state) {
  State.Idle -> "idle"
  else -> "busy"
}
.uppercase()
.trim()
val thread = Thread {
  work()
}
.also {
  register(it)
}
```

### Elvis

`a ?: b` stays on one line when it fits and its first operand is on one line. Otherwise, and always when there are two
or more `?:`, as in `a ?: b ?: c`, every `?:` starts a line. The count includes the `?:` in parentheses that form the
first operand or start its chain, so `(alias ?: declaration.name)?.let(::quote) ?: ""` breaks. A `?:` after a chain
with a call in it counts like one more link, so it starts a line as well and the chain breaks with it, unless the whole
expression is at most 25 characters wide: `reader.next() ?: break` and `id?.hashCode() ?: 0` stay on one line, while
`queue.removeFirstOrNull() ?: return false` breaks. A chain that starts with a call counts even when its links are
properties, as in `tag<Alias>()?.abbreviatedType ?: this`.
A `?:` after a call with no receiver is a guard or a fallback rather than a link, so it stays on the call's line while
that line holds at most 65 characters, not counting indentation or a comment after it, the same measure that decides
when parameters break: `val worker = parkedWorkersStackPop() ?: return false` stays, and a line of 66 characters breaks
before `?:`. What the line holds before the call counts, so a getter on its property's line moves to its own line
first, and a lambda breaks before the `?:` in it does. As a call argument such a `?:` keeps the rule for chains and
breaks past 25 characters, so `add(findMetadata(declaration) ?: return null)` puts the argument on its own lines.
A single `?:` that is the whole content of its parentheses is one value: it stays on one line when it fits, whatever
stands before it, as in `(doc.flatWidth() ?: Int.MAX_VALUE) > limit`, and breaks only with a first operand that
always breaks or with two or more `?:`.
An `as` or `as?` cast between the chain or call and `?:` doesn't change any of this. The cast stays on the last
link's line, the way `!!` does: `.singleOrNull() as? KtReturnExpression` above `?: return null`.
The `?:` are indented
like chain links, and a first operand that is a chain breaks too, so the `)` of its last call lines up with the first
`?:`. After a call whose arguments break, every `?:` starts at the column of its `)`, and after a `}` on its own line at
the column of the `}`, the same rules as for chain links, including a `!!`, index or `)` that follows the bracket, as in
`}[key]`.

```kotlin
val short = user?.name ?: "unknown"
val line = reader.next() ?: break
val unknown = rules
  .firstOrNull { it !in ruleIds }
  ?: return rules
val worker = parkedWorkersStackPop() ?: return false
val returned = block
  .statements
  .singleOrNull() as? KtReturnExpression
  ?: return null
val retried = getOrPromoteCancellingList(state)
  ?: return COMPLETING_RETRY
val previousNode: Node
  get() = correctPrevious() ?: findPreviousNonRemoved(previous)
val cached = cache
  .get(key)
  ?: database.load(key)
  ?: network.fetch(key)
  ?: throw IllegalStateException("missing key $key")
val avatar = viewModel
  .state
  .value
  .selectedConversation
  .participants
  .first()
  .profile
  .avatarUrl
  ?: defaultAvatarUrlForUser
val user = findUserById(
  id = userId,
  includeDeleted = false
)
?: return
val cached = synchronized(lock) {
  refreshIfStale()
  cache[key]
}
?: return
```

### Logical operators

`&&` and `||` stay on one line when they fit. Otherwise the line breaks after every `&&` and `||`, and the operands that
follow go at the continuation indent, deeper than chain links and bodies, so they don't read as new statements. Mixed
chains break all their operators at one level. A first operand that spans lines is indented one extra level, so its
links, or the inside of its `(…)`, sit deeper than the operands that follow, and a `)` lines up with them. Unlike `.`,
`?.` and `?:`, which start a line, these operators end one, as in ktlint, ktfmt and IntelliJ's default Kotlin style.

An expression always breaks when it is wider than 65 characters from its first operand to its last, even when the line
fits, so a test with that much in it reads as a list: `return next == null ||` above
`next.elementType in listClosers ||` and `next.elementType == KtTokens.SEMICOLON`. Shorter ones stay whole. One with an
operand that always spans lines, such as a chain that breaks, counts as that wide.
The measure is the one for a [call with two or more arguments](#argument-lists) and doesn't depend on the line limit.
It holds wherever the expression stands: as a value, as an argument, whose call then breaks like one with arguments
that always break, as a lambda body, which then breaks too, as an `if` or `while` condition, which then opens its
parentheses, and as a `when` condition, which also has a tighter measure of its own (see [When](#when)).

Operands in parentheses have a measure of their own: they open, with every operand inside on its own line at one
indent, when they hold three or more operands wider than 65 characters or don't fit, and otherwise stay on one line, as
in `(state is Finishing && state.isCancelling)` or two operands of any width that fit. Only in an expression that
breaks because it doesn't fit, without being that wide, do they open whenever it breaks.

After `=`, as a property's value, an expression body or the value of an assignment, an expression that always breaks
starts on the next line when its first line, through the first `&&` or `||`, would hold more than 65 characters, not
counting indentation. All operands then line up at the continuation indent. With a shorter first line the first
operand stays after `=`, as it does when it spans lines itself, and when the function's parameters have broken, since
the body stays on the `) =` line.

When two or more operands are chains, or start with one, none of them keeps its first link on a
[short receiver](#call-chains), so they break alike wherever they start: `this` above `?.node` in the first operand
and in the second. A single chain among the operands keeps it, as in `e.message` above `?.contains(…)`.

```kotlin
val ready = configuration
      .modules
      .filter { it.enabled }
      .all { it.isInitialized } &&
    session.isActive &&
    !session.isExpired
val enabled = featureFlags.isEnabled(FEATURE_NEW_CHECKOUT) &&
    user.hasCompletedOnboarding &&
    !user.isBlocked &&
    cart.isNotEmpty()
val valid = (
      user.active &&
      user.verified &&
      user.email.endsWith("@example.com")
    ) ||
    user.isAdmin ||
    user.hasRole(Role.OWNER)
val middle = user.isAdmin ||
    (
      user.active &&
      user.verified &&
      user.email.endsWith("@example.com") &&
      user.createdAt > threshold
    )
val structuresChanged = changedPublishedNames.isNotEmpty() ||
    addedPersistentStructure ||
    removedPersistentStructure
val hasPersistentTableOrIndexChanges =
    changedTransitions.isNotEmpty() ||
    renamedTables.isNotEmpty() ||
    newTables.isNotEmpty()
val imports = importDirectives.any {
  it.importedName?.asString() == name &&
      it.importedFqName?.asString() != fqName
}
val separator = element
      ?.node
      ?.elementType == KtTokens.COMMA ||
    element
      ?.node
      ?.elementType == KtTokens.ARROW
val cancelled = state is CompletedExceptionally ||
    (state is Finishing && state.isCancelling)
val small = a == null || b == null || c
check(
  segment === receiveSegment.value ||
      segment === sendSegment.value ||
      segment === bufferEndSegment.value
)
```

### Binary operators

Arithmetic, a single infix call, `in`, comparisons and equality stay on one line when they fit. Otherwise the line
breaks after every operator of the same precedence, and the operands that follow go at the continuation indent, as with
`&&` and `||`. Kotlin ends a statement at a line break before most of these operators, so they always end a line. A
first operand that spans lines is indented one extra level, so its links or block body sit deeper than the operands that
follow. Mixed precedences break at the outer operator first: `rowHeight * index` stays together inside a broken `+`.
Ranges are written with a space on each side, `0 .. 9` and `0 ..< count`, which keeps arithmetic operands readable as
operands (`n + 1 .. n + k`), and never break. `spaceAroundRanges` writes them tight instead (`0..9`), the
spelling of the Kotlin coding conventions. An inline `/* … */` comment in a range stays where it is: `21 /* tasks */ ..
20 + cores`.

A `+` that joins two or more string literals with spaces in them breaks when it is wider than 65 characters, even when
it fits, since each literal is a piece of text written to have its own line. A literal without spaces, such as the
`"\n"` that ends a message, doesn't count.

```kotlin
val message = "Mutex.onLock deprecated without replacement. " +
    "For additional details please refer to #2794"
```

A comment before `&&` or `||` moves after it, since the line breaks after the operator, so a comment on its own line
still sits above the operand it explains.

Parentheses around anything but `&&` and `||` stay on one line when they fit. Otherwise `(` ends its line, the inside
goes one indent deeper, and `)` starts the line after it, as in `"invalid" to (` above `Result(…) to UNFORMATTED` and
`),`. Parentheses that start a chain do the same, and the chain's links then line up with `)` like the links after a
call whose arguments break: `(` above `parser.parse(rewritten)` … `.first() as KtProperty`, then `)`, `.accessors` and
`.size` on lines of their own. A lambda, `when`, `try` or object literal on its own stays hugged, as in `({` … `})`. A
first operand in such parentheses doesn't take the continuation indent: its `)` goes back to the column of the line the
`(` is on, and the next operand stays after `)` when it fits, so `(` … `) + "K"` reads like `} doReturn 8L`. Any further
operands break as usual. A first operand that is a chain starting with such parentheses does the same, with its links
at the column of `)` and the next operand after the last link when it fits, as in `.distinct() + compiledRelease.id`.

```kotlin
it.name != "metadata" &&
    // Doesn't work, so it is skipped for now.
    !it.name.contains("wasm")
```

Two layouts keep an operand on its operator's line instead. `to` pairs break inside their second operand: `"key" to
Screen(` stays together and the arguments break. Infix calls, `in`, comparisons and equality with an operand that
always breaks keep each operator between the operands: after a block, such as a trailing lambda that does work, a
`when` or a call whose named arguments always break, as in `} doReturn 8L` or `) != EntityInsertResult.Ignored`; at
the end of a broken chain, as in `?.toBoolean() == true`; and before one, with the next operand's receiver or call on
the operator's line, as in `} and whenCreating(1) {` or `versions == versions` followed by `.distinct()`. Arithmetic
breaks after its operators, with one exception: when it has exactly two operands, the first always spans lines and the
second is a plain value (a name, a literal, a string or a property path such as `release.databaseId`), the second stays
on the first one's last line when it fits there, as in `.count { it == '\n' } + 1` or `} + "K"`. The first operand then
takes no extra indent, since no operand follows on a line of its own. A second operand that makes a call is a step of
its own and breaks as usual, and so does one that doesn't fit: it goes on the next line at the continuation indent.

`in`, a comparison or equality between a chain and a plain value that doesn't fit breaks the chain instead of the
operator, so the value doesn't dangle on a line of its own: the links go on their own lines, and the operator and the
value stay on the last link's line, as in `.withoutTrailingWhitespace() == originalSource`. One that fits stays on
its line, and a second operand that makes a call breaks after the operator as usual.

Assignments keep their operator on the target's line and lay out the value like a property initializer.

```kotlin
val total = price * quantity + shipping - discount
val message = formatRequestHeader(request.method, request.path) +
    formatRequestBody(request.body, request.contentType)
val position = header.height +
    rowHeight * index +
    divider.thickness * (index - 1) +
    paddingTop
val visibleRange = layoutInfo.firstVisibleItemIndex.coerceAtLeast(0) until
    layoutInfo.lastVisibleItemIndex.coerceAtMost(items.lastIndex)
val unchanged: Boolean = formattedSourceOfTheWholeFileAfterLayout
  .withoutTrailingWhitespaceAndLineBreaks() == originalSource
val all = localUsers
      .filter { it.active }
      .map(User::id) +
    remoteUsers
      .filter { it.active }
      .map(User::id) +
    cachedUsers.map(User::id)
val scenarios = uniqueInsertCases.map { modelCase ->
      log(modelCase)
      ignoredBulkInsert(modelCase)
    } +
    recursiveUpdateConflictCases.map { modelCase ->
      log(modelCase)
      missingRecursiveUpdate(modelCase)
    }
val routes = mapOf(
  "checkout.payment.confirmation" to PaymentConfirmationScreen(
    orderId,
    paymentMethod,
    showReceipt,
    analyticsTracker,
    logger
  ),
  "home" to HomeScreen()
)
val statement = mock<SQLiteStatement> {
  on {
    getLong(0)
  } doReturn 8L
}
val hash = 31 * rowResult +
    when (cell) {
      is ByteArray -> cell.contentHashCode()
      else -> cell.hashCode()
    }
val until = (0 ..< count).toList()
val line = substring(0, offset)
  .count { it == '\n' } + 1
val arguments = listOf(
  namedArgument("connection", "connection"),
  namedArgument("schema", "this")
) + extra
val inputs = fixture
      .task
      .committedInputs
      .toSet() -
    originalInputs.toSet()
```

### Infix calls

Two or more infix function calls in a row are a chain, like the calls of a query DSL:
`SELECT FROM BOOK WHERE (…) LIMIT 10`. A chain stays on one line when it fits and is at most 65 characters wide.
Otherwise every call starts its own line with the function's name, at the continuation indent under the first operand,
so the names read down like clauses. A chain with an operand that always spans lines breaks as well.

A chain that starts with a plain name, alone or with a call that has arguments as in `SELECT.COLUMN(…)`, always breaks,
however short it is, when

- it has a clause in parentheses, an operand after an infix call as in `WHERE (…)` or `SET (…)`. Such a clause is the
  part worth reading. This includes subqueries.
- it is written in parentheses itself, as in `(SELECT COLUMN BOOK.ID FROM BOOK).compile()`. Parentheses that are an
  operand of another operator only group it, so `(id BETWEEN first AND last) to "between"` stays on one line.

`SELECT FROM BOOK ORDER_BY BOOK.ID.ASC()` is neither, so it stays on one line until parentheses are written around it.
Chains in an `if`, `while` or `when` condition, in the range of a `for` loop or in a string template follow only the
width.

When a broken chain starts with a call that has arguments on a plain name, such as `SELECT.COLUMNS(…)`, the call also
starts its own line, level with the infix calls, since it is one more clause. A call without arguments stays on its
name, as in `header.toInt()` above `or first.toInt()`, and one with a comment next to its `.` keeps the layout of a
[call chain](#call-chains).

Kotlin only continues an expression on a line that starts with a name inside `(…)` or `[…]`. A chain that breaks
anywhere else gets parentheses: `(` ends its line, the chain goes one indent deeper, and `)` starts the line after it.
Parentheses already in the input stay, and open the same way when the chain breaks. Links after them line up with the
`)`, as after any receiver in parentheses. A chain that is an argument needs none, because the call's own parentheses
allow the line breaks.

```kotlin
val books = SELECT FROM BOOK ORDER_BY BOOK.ID.ASC()

fun find(id: Long) = (
  SELECT
      FROM TODO_LIST
      WHERE (TODO_LIST.ID IS id)
)

fun itemsFor(listId: Long) = (
  SELECT
      FROM TODO_ITEM
      WHERE (TODO_ITEM.LIST IS listId)
      ORDER_BY arrayOf(TODO_ITEM.COMPLETED.ASC(), TODO_ITEM.TITLE.ASC())
)

val authors: List<Author> = (
  SELECT
      FROM AUTHOR
      WHERE ((AUTHOR.FIRST_NAME LIKE "Foo%") AND (AUTHOR.LAST_NAME IS_NOT "Bar"))
      LIMIT 10
)
.execute()

val titles = (
  SELECT
      .COLUMNS(AUTHOR.FIRST_NAME, BOOK.TITLE)
      FROM AUTHOR
      LEFT_JOIN BOOK
      ON (BOOK.AUTHOR IS AUTHOR.ID)
)

val flags = (
  (permissionsMask shl PERMISSION_SHIFT_BITS)
      or (visibilityMask shl VISIBILITY_SHIFT_BITS)
      or ownerFlagsForCurrentUser
)
```

The rule goes by structure, not by names, so it holds for bit operations as well as for queries. These keep the layout
of [binary operators](#binary-operators) instead:

- A single infix call, and a chain made only of `to`.
- A chain with an operand that is a lambda, or a call with a trailing lambda, that spans lines. The next call follows
  its `}`, as in `} and whenCreating(1) {`.
- A chain outside brackets where a `(` before it would join what precedes it: after an annotation, and after a class
  without a body, where it would start the primary constructor.

### If

An `if` stays on one line when it fits, braces included only if the input has them: `if (!iterator.hasNext()) return
null`, `if (value == 1) expect(2) else expect(4)`. Otherwise every branch gets braces, the whole `else if` chain
together, with `} else {` and `} else if (…) {` on the closing brace's line. An `if` that is a statement of a block,
the last one of a lambda included, also gets braces when it is wider than 65 characters, not counting its indentation:
`if (!outcome.idempotent) {` above `failures += "$label: ${file.path}: not idempotent"`. Guards are measured the same
way: `if (closed) return` stays on one line, and `if (closed) return updateCellSendSlow(…)` gets braces. An `if` used
as a value, after `=` or `return` or as an argument, gets braces only when it doesn't fit, and keeps `if` on the line
of `=` or `return`. Added braces count like braces in the input for every other layout rule: a property whose
`if` gets braces always spans lines, and a chain link with such an `if` argument always breaks, so
`verify(view).attach(` stays together when its `if` argument gets braces.

A condition that doesn't fit breaks inside its parentheses, with `(` ending the `if` line and `) {` starting the line
after the condition, and an `&&` or `||` condition puts every operand on its own line. So does an `&&` or `||` condition
that [always breaks](#logical-operators), one wider than 65 characters. A chain condition does the
same whenever the chain breaks. A condition that is a single call stays hugged to the parentheses and breaks its
arguments instead.

An expression body that is an `if` follows the parameter rule for bodies that break: when the `if` doesn't fit on one
line and its first line, up to and including `{`, is longer than 65 characters, the parameters break first.

An `if` with comments between its parts always breaks, and the comments move with the code they explain when braces
are added. A comment after the condition opens the branch, as `{ // comment` or on its own line inside it. A comment at
the end of a branch's line stays at the end of that line inside the braces, and so does one after the last branch,
except in a `when` entry's block, where it stays after `}`. A comment on its own line before `else` moves to the top of
the branch it introduces. An inline `/* … */` after `else` stays there, as `} else /* comment */ {`. Comments inside
the condition, or around a branch that already has braces other than that inline one, leave the `if` copied through. So
does a comment that ends a line in the middle of a branch inside brackets, where the code only continues on the next
line because of the brackets, as in `run(if (a) b // comment` above `or c else d)`: braces would split that branch.

```kotlin
if (!iterator.hasNext()) return null
if (mutex.tryLock()) { // if we can acquire the lock
  doLockedSignalCompleted(cause, handled)
}
val value = if (isClosedForReceive) {
  null
} else {
  // Return the last sent element.
  lastConflatedElement as E
}
if (it.active) {
  loggedInFlow.onNext(route.content)
} else {
  route.toLogin(loggedInFlow, sessionRepository, analytics, navigator)
}
if (
  entering
    .presenters()
    .any { !it.isBound() }
) {
  attach(entering)
}
if (
  newContext == this.context &&
  newCapacity == this.capacity &&
  newOverflow == this.onBufferOverflow
) {
  return this
}
if (assertReturnTypeSameAsFirstParamType(
  firstMethod = objectToDbValueMethod,
  secondMethod = dbValueToObjectMethod
)) {
  return
}
val sharedFlow = if (usingStateFlow) {
  upstream.stateIn(sharingScope, started, 0L)
} else {
  upstream.shareIn(sharingScope, started, replay)
}
internal fun <T> recoverResult(
  state: Any?,
  uCont: Continuation<T>
): Result<T> = if (state is CompletedExceptionally) {
  Result.failure(recoverStackTrace(state.cause, uCont))
} else {
  Result.success(state as T)
}
```

### When

A `when` always goes on its own lines, with one entry per line. Blank lines between entries are kept, capped at one.

An entry's body stays on the line of `->` and breaks inside, like the same expression anywhere else: a call breaks its
arguments, a chain puts every link on its own line, and an `if` or a nested `when` opens on the arrow line. A body in
braces is laid out as a block, after [`redundantWhenBraces`](#redundantwhenbraces) has removed the braces it can.

An entry with several conditions puts each one on its own line, however short, so sibling entries always have the same
shape. The body follows the last condition.

A condition joined by `&&` or `||` with two operands stays on one line when it fits and is at most 65 characters wide,
the measure for [logical operators](#logical-operators) everywhere. One with three or more, counting
the operands inside parentheses, breaks after every operator when it is wider than 25 characters, even when it would
fit, so a condition with structure always reads as a list. Very short ones stay whole:
`x < 0 || y < 0 || z < 0 -> outside()`. A condition that breaks puts the following operands at the continuation
indent. The body is indented from the line its `->` is on, so it sits under the last condition, and a closing `)` or
`}` lines up with that line. A parenthesized operand stays on one line when it fits.

An expression body that is a `when` follows the parameter rule for block bodies: the parameters break when the first
line, up to and including `{`, is longer than 65 characters.

```kotlin
val isVisible = when (type) {
  USE_CASE,
  SHARED_USE_CASE -> false
  INTERACTION_USE_CASE -> true
}
when {
  error.isNetworkException() && retryCount < 3 -> Flowable.timer(delay, TimeUnit.SECONDS)
  compound != null &&
      orderings.isEmpty() &&
      limit == null -> copy(compound = null)
  (isView && step is ViewCollectionStep) ||
      (!isView && step is ModelCollectionStep) -> step.observing {
        deferred += it is Deferred
      }
  else -> step
}
when (event) {
  is Start -> pongRef.tell(Ball(0), self)
  is Named -> reporter.error(
    "belongsToIndex '${membership.indexName}' is only valid on a persisted property of a @Table",
    membership.property
  )
  is Ball -> if (msg.count >= N_MESSAGES) {
    sender.tell(Stop(), self)
    context.stop(self)
  } else {
    sender.tell(Ball(msg.count + 1), self)
  }
  is Column -> when (nullness) {
    Nullness.Nullable -> value.node
    Nullness.NotNull -> add(output)
  }
}
```

Comments above an entry or at the end of its line stay there, and one after `{` stays on that line. A comment after `->`
stays there too, and the body moves to the next line, one indent in.

```kotlin
when (cur.sendersCloseStatus) {
  // The cell is empty.
  CLOSE_STATUS_ACTIVE -> // the channel is neither closed nor cancelled
    constructSendersAndCloseStatus(cur.sendersCounter, CLOSE_STATUS_CLOSED)
  else -> return // the channel is already marked as closed or cancelled.
}
```

A guard stays on the condition's line and follows the same rule. A guard that breaks puts every operand on its own
line at the continuation indent, so they line up, and `if` stays on the entry's line.

```kotlin
-1L if conflictAlgorithm == CONFLICT_IGNORE -> Ignored
-2L if a && b -> Short
-3L if conflictAlgorithm == CONFLICT_IGNORE && adapter.withoutRowId -> Ignored
-4L if
    conflictAlgorithm == CONFLICT_IGNORE &&
    adapter.withoutRowId &&
    !replace -> Ignored
```

A semicolon after an entry, which stays when [`redundantSemicolons`](#redundantsemicolons) is disabled or keeps it
before a lambda condition, goes at the end of the entry's last line, `1 -> a;`, wherever the input had it. A `when`
with a comment in its header, before an entry's `->`, in a guard, or between an entry and its semicolon, is copied
through.

### Try

A `try` goes on its own lines, however short, with `} catch (…) {` and `} finally {` on the closing brace's line. Only a
`try` whose bodies are all empty stays on one line. A `try` used as a value keeps `try` on the line of `=`, `return` or
`->`. An empty body stays `{}`, and a comment after an opening brace stays there.

An expression body that is a `try` follows the parameter rule for block bodies: the parameters break when the first
line, up to and including `{`, is longer than 65 characters.

```kotlin
val immediate = try {
  main.immediate
} catch (e: UnsupportedOperationException) {
  null
}
try {
  close()
} catch (_: Exception) {}
try {
  loop()
} finally { // paranoia
  eventLoop?.decrementUseCount()
}
internal actual fun systemProp(
  propertyName: String
): String? = try {
  System.getProperty(propertyName)
} catch (e: SecurityException) {
  null
}
```

A `try` with a comment between its sections, such as between `}` and `catch`, has no layout yet and is copied through.

### Loops

A loop body is always a block, because [`loopBraces`](#loopbraces) has given every body braces, and a loop repeats work
that should start its own line. A body that is still bare, with the rule disabled or a comment before it, is copied
through, and so is a labeled or annotated block. The same goes for an `if` with such a block as a branch. An empty body
stays `{}`, and a `while` with no body at all stays `while (busy());`. A label is followed by one space:
`retry@ while (true) {`.

A `for` header or `while` condition that doesn't fit breaks like an `if` condition: inside its parentheses, unless it is
a single call, which stays hugged to the parentheses and breaks its arguments. `do`-`while` keeps `} while (…)` on the
closing brace's line.

```kotlin
for (x in numbers) {
  if (x % prime != 0) send(x)
}
for ((label, case) in mapOf(
  "running the query" to (IllegalStateException("cannot run the query") to null),
  "mapping a row" to (IllegalArgumentException("cannot map row") to mock<SQLiteStatement>())
)) {
  run(label, case)
}
while (
  usedNames.any { it.normalizedSqlIdentifier() == temporaryName.normalizedSqlIdentifier() } &&
  attemptsSoFar < maximumAttempts
) {
  next()
}
do {
  step()
} while (running)
```

### Lambdas

A lambda stays on one line when it fits and its single statement computes a value from the lambda's parameters. A body
that does work always goes on its own lines: one that calls something not reached through a parameter
(`database.load(key)`, `log(item)`), assigns, or is control flow (`if`, `when`, `return`). An operator expression does
work only when every operand does. An infix call is a call on its left operand, so it does work when that operand does:
`on { version } doReturn 1` and `alias(libs.plugins.kotlin.jvm) apply false` break, while `key to lookup(key)` stays.
Bodies with more than one
statement, or that don't fit, also break. This holds for a short lambda in an operand too, as in
`uniqueInsertCases.map { modelCase ->` before a `+`. A lambda that does work but is passed inside the parentheses rather
than trailing stays on one line when it fits, and instead its argument list breaks when it has other arguments. An empty
lambda is `{}`. Parameters are separated by `, `, destructured ones as `(key, value)`, and a label stays attached to the
brace (`label@{`). A trailing lambda goes on its own lines whenever the call's arguments break, so its body never hides
behind a multi-line argument list. The arguments also break when the body's first line, up to where it can break,
wouldn't fit after the `{`, unless the call has at most one argument and the body is a single statement that computes
a value, which goes on its own lines while the argument stays on the call's line. A function whose expression body
starts with a call with a trailing lambda breaks its parameters first, as described under parameter lists. A comment
on the `{` line stays there and keeps the body broken. A body that is a single `&&` or `||` expression breaks after
every operator when the lambda breaks.

```kotlin
val names = items.map { it.name }
val total = items.fold(0) { acc, item -> acc + item.count }
val any = items.any { it.id == selectedId }
val user = withContext(Dispatchers.IO) {
  database.load(key)
}
require(capacity >= 1) {
  "Capacity must be at least one, but it is $capacity, which is too low for a channel of this kind and size"
}
user?.let {
  save(it)
}
listOf(1, 2, 3).forEach { value ->
  println(value)
  println(value * 2)
}
items.forEach label@{
  if (it.skip) return@label
  process(it)
}
dialog(
  title = "Delete",
  message = "Are you sure?"
) { confirmed ->
  if (confirmed) delete()
}
items.forEach { item -> // log every item
  log(item)
}
items.filter {
  it.active &&
      it.verified &&
      it.email.endsWith("@example.com")
}
val job = launch(
  start = CoroutineStart.UNDISPATCHED
) {
  select<Unit> {
    channel.onReceiveCatching {
      expectUnreached()
    }
  }
}
public fun <T> Flow<T>.takeWhile(
  predicate: suspend (T) -> Boolean
): Flow<T> = flow {
  val collector = TakeWhileCollector(this, predicate)
  collect(collector)
}
fun readerConnections(count: Int) = apply {
  require(count >= 0) { "Reader connection count cannot be negative: $count" }
  readerConnections = count
}
override fun authCredentials(
  userName: String,
  password: String
): Single<Boolean> = Single.fromCallable { password == "psw" }
Flowable.create<String>(
  { subscriptionActivations++ },
  BackpressureStrategy.BUFFER
)
```

### Strings

A string's value never changes, and a long string is not split. A `${…}` template is laid out on one line with normal
spacing, as in `"x ${left + right} y"`, even when that takes the line past the limit. The same goes for templates in
multi-line strings. Inside a template, a chain of several calls stays on one line too. A template that can't go on one
line, such as a `when` or a lambda with several statements, puts its code on its own lines one indent in, with `}` back
at the indentation of the line it starts on. In a multi-line string that is the indentation of the string's text. A
template with comments is copied through.

```kotlin
val message = "Should not be reached, ${
  actionIndex.value.let {
    when {
      it < 0 -> "already finished"
      else -> "the last executed action was $it"
    }
  }
}"
```

A multi-line raw string is re-indented when its call to `.trimIndent()` or `.trimMargin()` removes that indentation
again, so the value provably stays the same. Its text goes one indent in from the line the string starts on, keeping its
own relative indentation, and the closing `"""` goes back to that line's indentation. Under `.trimMargin()` every line
starts at the `|`. This applies only when the call has no arguments, the first and last lines are blank and the
indentation has no tabs. `.trimIndent()` also needs a string without templates, since a template's value could change
the common indentation, and no blank line with more indentation than the text. `.trimMargin()` needs a `|` on every line
that isn't empty. No line of text may end with spaces, since the printer would drop them. Any other multi-line string is
kept exactly as written, because its indentation is part of its value.

```kotlin
error(
  """
    |Does not start with expected lines
    |=== Actual result:
    |$result
  """.trimMargin()
)
```

### Comments

Comments keep their order and their placement relative to code: on their own line, at the end of a line (including a
`//` comment right after an opening brace), or inline between code. A block comment right after an opening brace goes on
its own line inside the body. The text of `//` and `/* */` comments is never changed apart
from trailing spaces and the indentation of continuation lines. KDoc is laid out (see below). Blank lines before
comments are capped at one, like all blank lines. A block comment in front of a declaration moves above it; in front of
a parameter it stays inline. A trailing comma goes before a comment at the end of the last item's line, and removing the
comma leaves the comment in place.

When every continuation line of a block comment starts with `*`, each is aligned to ` *`. Otherwise the comment keeps
its shape: every continuation line moves by as much as the indentation of the line the comment starts on changes, also
when the comment follows code on that line. A continuation line doesn't move left of that line's new indentation, so
lines that were further left than the comment's line stop there. Written with 4-space indentation,

```kotlin
    fun first() {
        /* Text that continues
           under the first line. */
        call() /* after
                  code */
```

becomes

```kotlin
  fun first() {
    /* Text that continues
       under the first line. */
    call() /* after
              code */
```

Comments among a declaration's annotations and modifiers stay where they are, each annotation on its own line. A `//`
comment that would take its annotation's line past the limit moves to its own line above that annotation, so the
annotation doesn't break just because of the comment:

```kotlin
@Test // overrides previous buffer
fun testBufferDropLatestOverrideBuffer() = checkConflate(1, BufferOverflow.DROP_LATEST) {

// do not remove the MULTIPLE_DEFAULTS suppression: required in K2
@Suppress("MULTIPLE_DEFAULTS_INHERITED_FROM_SUPERTYPES_DEPRECATION_WARNING")
final override fun cancel(cause: Throwable?): Boolean
```

On a parameter such a comment stays after its annotation even past the limit, because its place decides whether the
annotations in the list go on [their own lines](#parameter-lists).

A `/* … */` comment between an annotation and code on the same line goes on its own line below the annotation, the
same as one written on its own line there, while one that ends the annotation's line stays at its end. This holds for
declarations and accessors alike, also before a bare `get` or `set`. After a modifier keyword, which stays on the line
of what it modifies, the comment stays inline:

```kotlin
var injected = 0
  @Inject
  /* keep */
  set

var guarded = 0
  private /* keep */ set
```

The same rules hold inside parameter lists, argument lists, call chains and `&&`, `||` and `?:` expressions:

- An end-of-line comment stays after its item, comma, link or operator, and breaks the list, chain or expression. A
  `/* … */` after the last item of a list doesn't break it, even when the line ends there.
- An own-line comment stays on its own line above the item or link that follows it.
- An inline `/* … */` stays attached to the item after it and doesn't force a break, also in declaration headers. That
  includes one that starts a line in a broken list, such as `/* only CPU */ onlyBlocking: Boolean`, one that starts
  the line of an operand after a broken operator, and several in a row.

```kotlin
fun first() { // after brace
  call() // trailing
  /* own line */
  other()
}
save(
  user, // why user
  overwrite = true
)
val total = items
  .filter { it.active } // filter first
  .count()
val x = a && // left
    b
fun <T> /* explanation */ convert(value: T, /* target */ type: KClass<T>): T
```

#### KDoc

A KDoc that starts its line in the output is laid out from its Markdown content, so its line breaks don't depend on
the input. That includes a KDoc the input has after code on the same line, such as after `{` or the declaration
before it, when layout gives it a line of its own:

- One paragraph that fits on one line becomes `/** Text. */`. Anything else puts `/**` and `*/` on their own lines,
  with every line in between starting with ` * `. Text after `/**` moves to the next line, and lines without `*` get
  one, keeping indentation beyond their common indent.
- Paragraphs are filled to the line width, with repeated spaces collapsed outside code spans. Code spans are never
  split. A word longer than the width, such as a URL, gets a line of its own. A word that would be read as the start
  of another block if it started a line, such as `@Provides`, `-`, `1.`, `#`, `>`, `|` or a fence, stays on the line
  of the word before it, so filling never turns text into a tag, list item, heading, quote, table or code block.
- List items (`-`, `*`, `+`, `1.`, `1)`) start a new line and continue with a hanging indent under their text.
- Each block tag (`@param`, `@return`, …) starts a new line and continues without indent. The first tag is preceded
  by a blank line. Tags are never reordered.
- Fenced and indented code blocks, tables, headings, block quotes and horizontal rules are kept line for line.
- Blank lines at the start and end are removed, and runs of blank lines become one.

A KDoc that the layout can't read safely is only aligned like a block comment: banners (`/***`, `**/`), code spans
or fences left open, and KDoc that stays after code on the same line, such as one after `(` in an argument list or
after a statement.

```kotlin
/**
 * Returns `true` if this channel was closed by an invocation of [close] or its receiving side was
 * [cancelled][ReceiveChannel.cancel]. This means that calling [send] will result in an exception.
 *
 * - `local` cache, which is fast but may be stale when the remote changed recently and the sync job hasn't run yet
 * - remote
 *
 * @param force whether to skip the cache even when it is fresh, which is useful in tests and when the user pulls to
 * refresh
 * @return the loaded users
 */
```

## Roadmap

- **Layout coverage.** Nodes without a layout are still copied through (see [Unsupported nodes](#unsupported-nodes));
  the `corpus` example ranks what remains. The corpus has none left, so new ones come from code it doesn't cover yet.
- **Semantic fixes.** The formatter only sees syntax: it resolves no names and knows no types, so it is fast,
  deterministic and needs no classpath. Rewrites that need types belong in a separate, opt-in command, `fix` below,
  built on the K2 Kotlin Analysis API: removing any type that equals the inferred one, expanding `*` imports into
  explicit ones, naming every argument of a Kotlin call with more than one argument
  (`buildMessage(template = template, …)`, skipping varargs and calls without stable parameter names, such as Java
  methods and function-typed values), and turning lambdas into callable references. Its output depends on more than
  the classpath: the module's other files, its compiler arguments and plugins, and the analyzer's Kotlin version. So it
  can't read stdin or cache per file, and the formatter version doesn't pin its output.
  Not decided yet; the plan so far:
  - **Host.** A CLI can't describe a module, so the first host is a Gradle task that takes each Kotlin compilation's
    sources, classpath and compiler arguments, as detekt does for type resolution. That makes it follow the Gradle
    plugin. Rules use only the user-facing Analysis API, so the planned IntelliJ plugin can run the same rules on the
    IDE's model.
  - **Proof.** A clean compile doesn't show that meaning is kept: `es.submit { compute() }` calls
    `submit(Runnable)` and its future returns `null`, while `es.submit(::compute)` calls `submit(Callable)` and returns
    `42`. Each edit is applied to a copy of the file, which is analyzed again. Every call and reference must resolve to
    the same symbol with the same argument mapping, type arguments and receivers, every declaration must keep its
    exact type, and no new diagnostic, warning included, may appear. Any other difference drops the edit. Because
    declarations keep their types, other files see no change, so all edits come from one analysis and are verified
    file by file.
  - **With `format`.** Rules edit tokens, never whitespace. Running `format`, `fix` and `format` again must reach a
    point where neither changes anything. `format` never needs `fix`, and `fix` output is only new input to it, so the
    [output contract](#output-contract) still holds. Only `format --check` should gate CI: a dependency update can make
    `fix --check` fail without any source change.
  - **Failure.** A file that doesn't analyze cleanly is skipped and reported, an edit that fails its proof is dropped
    on its own, and a file is written whole or not at all.
  - **Rules**, each enabled separately, in order of how hard they are to prove:
    1. Named arguments. The rule only inserts names, and its proof stays within the call. Naming can still change the
       target: in a class with `fun foo(b: String, a: Int)`, `foo(1, "x")` calls a top-level `fun foo(a: Int, b:
       String)`, while `foo(a = 1, b = "x")` calls the member. A library that renames a parameter breaks code this
       rule already named. Common code in a multiplatform module is analyzed as common.
    2. `*` import expansion. An explicit import outranks declarations in the same package and even the same file,
       while a `*` import doesn't, so expanding `import a.*` to `import a.foo` can move `foo("s")` from a local
       `foo(Any)` to `a.foo(String)`. Imports bring in every overload of a name, so a `*` import is replaced as a
       whole or not at all. Operator conventions and KDoc links need imports too, and default imports differ per
       platform. Sorting is left to `format`. Expansion lets `unusedImports` and `redundantType` act on files they
       skip today.
    3. Inferred types. The declared type steers inference (`val x: List<String> = emptyList()`), so whether removing
       it keeps the type comes from analyzing the edited copy, and types compare exactly, not as rendered: platform
       types, type aliases and anonymous objects differ. Explicit API mode comes from the module's compiler arguments
       and must agree with `explicitApi`. Open: how this relates to `redundantType`'s `EXPRESSIONS` level, which
       removes a declared supertype on purpose.
    4. Callable references. Besides the target of the lambda's own call, the enclosing call can switch overloads: the
       `submit` case above, `fun interface` overloads, and `() -> Unit` against `() -> T`. A bound reference evaluates
       its receiver once, when it's created: `a.b::foo` reads `a.b` only then, and a reference to a member of an unset
       `lateinit` property throws. Two references to the same function are equal while two lambdas aren't, which
       matters when removing listeners. `bar { twice(it) }` becomes `bar(f = ::twice)` when a parameter with a default
       comes before `f`, and a Java getter needs `File::getName`, not `File::name`. No syntax-only subset is safe,
       because one file can't see overloads elsewhere in its package or the members of a receiver.
  - **Spike first.** Before committing, check: the artifacts, since the `*-for-ide` jars come from JetBrains
    repositories rather than Maven Central; whether the Analysis API's unshaded IntelliJ PSI can sit beside the
    shaded PSI of `kotlin-compiler-embeddable`, or needs its own classloader or process with text edits as the only
    shared form; time and memory on kotlinx.coroutines; analyzing edited copies in standalone mode; and compiler
    plugins such as serialization and Compose. The standalone Analysis API isn't stable yet, and the analyzer's Kotlin
    version is the newest one a project can use.
  - **Non-goals.** Scripts (`.kts`), generated sources and, at first, non-JVM targets.
  - **Testing.** The `corpus` example takes bare directories. A semantic corpus needs projects that build.

## Configuration

| Option | Default | Effect |
|---|---|---|
| `maxLineLength` | 120 | Line width the layout fits within |
| `indent` | 2 | Indentation of bodies, argument and parameter lists, and chains |
| `continuationIndent` | 4 | Indentation of lines that continue after `=`, `&&`, `\|\|` or another operator, of supertypes and of `where` clauses |
| `namedArgumentsOnSeparateLines` | `true` | More than one named argument puts each on its own line |
| `trailingCommas` | `false` | Broken parameter and argument lists end with a trailing comma |
| `spaceAroundRanges` | `true` | `..` and `..<` have a space on each side; without it they are tight |
| `typeInference` | `NAMED_CALLS` | Which expressions `redundantType` removes declared types for |
| `explicitApi` | `true` | Public and protected declarations keep their declared types, and `public` modifiers stay |
| `disabledRules` | empty | Rule ids to skip |

Every option changes the output in a fixed way. No option preserves the input's layout, and no comment turns
formatting off for part of a file.

### Config file

A project sets its options in a `.kotlinformat` file, which every way of running the formatter reads, so that the
command line, the build and the editor produce the same output. Without a file the defaults apply.

```
# .kotlinformat
version = 1.0.0
maxLineLength = 100
typeInference = EXPRESSIONS
disabledRules = sortImports, expressionBody
formatScripts = false
exclude = vendor, **/fixtures/*.input.kt
```

- Each line is `option = value`, with the option names and values of the table above and the three options below.
  `disabledRules` and `exclude` take values separated by commas. Blank lines and lines that start with `#` are
  ignored.
- `version` is the formatter version the project requires. Output can differ between versions, so a formatter of
  another version refuses to run instead of formatting differently. Without it, any version formats the project.
- `formatScripts` says whether `.kts` files are formatted. It is `true` by default.
- `exclude` lists files and directories that are not formatted, as paths relative to the config file's directory,
  written with `/`. `*` and `?` match within a name and `**` matches across directories, so `*.kts` matches only
  scripts next to the config file and `**/*.kts` matches all of them. A pattern that matches a directory excludes
  everything in it.
- `formatScripts` and `exclude` decide which files are formatted, not how. They apply to every file the formatter
  is given, also one named directly, so an editor or a hook can pass any file and get the project's choice.
- A file is formatted with the nearest `.kotlinformat` in its directory or its parents, looking no further up than
  the root of the Git repository (the directory that holds `.git`). Files are not merged: a nested file replaces
  the outer one for everything below it, and options it doesn't set take their defaults.
- An unknown option, an invalid value, an unknown rule id or an option set twice is an error, reported with the
  file and line. No file is written or listed until every config file involved is valid.

The CLI finds and applies these files per file, and to stdin as described below. The Gradle plugin runs the CLI on the
root project's directory, so it applies them the same way, and keeps the CLI's cache in the root project's build
directory. It unpacks the executable it bundles into the task's temporary directory and runs it there. The property
`-Pkotlinformat.executable=<path>` selects another command for both Gradle tasks, and the check task tracks its contents
as an input. The [IntelliJ plugin](#intellij-plugin) passes each file to the CLI on stdin, so the CLI applies the config
file. Neither plugin resolves versions: each runs the formatter of its own version, and a `version` that formatter
doesn't match is an error.

### Command line

- `kotlinformat <path>...` formats files in place, and `--check` only lists those that need formatting. Directories
  are searched recursively, skipping hidden and `build` directories. Links to directories are followed, except a
  link back to a directory that is being searched.
- `kotlinformat -` formats stdin to stdout as a `.kt` file with the config file for the current directory.
  `--stdin-name <path>` formats it as the file at that path, which need not exist: a `.kts` path is formatted as a
  script, the config file for that path applies, and errors name that path instead of `<stdin>`. When the config
  file excludes the path, by `exclude` or `formatScripts = false`, stdin is printed unchanged and the exit status is
  `0`, so an editor or hook can pass every buffer and get the project's choice. Files and stdin are read as UTF-8,
  and output and messages are written as UTF-8 whatever the locale.
- Files are formatted in parallel. Results are reported in path order, so the output, the files written and the exit
  status are the same as formatting the files one by one. All directories are searched and every config file involved is
  read before any file is formatted, and when several config files can't be used, the one for the first file in path
  order is reported. Formatting, also of stdin, always runs on threads with a fixed 16 MiB stack, so whether a deeply
  nested file formats doesn't depend on the computer or the number of workers.
- Inputs that an earlier run found formatted are not formatted again. The CLI keeps a hash of each input that
  formatted to itself, together with the options and whether it is a script, in one file per formatter build in the
  user's cache directory (`~/Library/Caches/kotlinformat`, `$XDG_CACHE_HOME/kotlinformat` or `~/.cache/kotlinformat`,
  `%LOCALAPPDATA%\kotlinformat`). Only such inputs are remembered, never failures or inputs that need formatting, so
  a run reports and writes exactly what it would without the cache. A file that formatting rewrote is remembered by
  the next run that finds it formatted. `--cache-dir <dir>` puts the cache elsewhere and `--no-cache` turns it off.
  A cache that can't be read or written is ignored.
- A file that doesn't parse is left unchanged with a warning and doesn't change the exit status. A project can use a
  Kotlin version newer than the one the formatter reads, and new syntax in one file
  must not fail its build until a new formatter is out. The formatter can't tell new syntax from a mistake, but the
  compiler reports a mistake anyway. Every such file gets a line with the position, and one more line gives
  their number and that Kotlin version. The Gradle tasks log these lines as warnings; a check that is up to date doesn't
  repeat them. Stdin that doesn't parse is still an error with exit status `2`, because an editor or hook has to know
  that it didn't get formatted text back. A formatter bug still fails the run: `exclude` skips such a file until it is
  fixed.
- A file the formatter fails on, with an internal formatter error or because it can't be read or written, is reported
  with its path and left unchanged, and the other files are still formatted. Exit status `0` means success, `1` means
  that `--check` found files that need formatting and nothing failed, and `2` means a usage or config error or a file
  that failed. An error outside any one file also exits with `2`, never `1`, so a build that reads `1` as "needs
  formatting" can't mistake a crash for it. The Gradle plugin reads `1` that way only when files are listed and reports
  an error otherwise.

### Bundled executables

The Gradle and IntelliJ plugins bundle the command for macOS and Linux on x64 and ARM64, and run the one for the
computer. The Linux executables are linked statically with musl, so they need no particular C library or distribution.
Any other platform needs a `kotlinformat` command built there, set as described for each plugin. Windows is one of them:
it is not tested or released, but a build from source works out its own platform and bundles the command for it.

### IntelliJ plugin

The plugin in `intellij-plugin` adds no formatting of its own: it runs the command line on the editor's text with
`--stdin-name`, so the config file, the version it requires and the files it excludes apply as everywhere else.

- **A separate process.** The formatter runs as a child process, one per file, and no daemon stays behind. The IDE loads
  no formatter code, so formatting doesn't depend on the IDE's Kotlin version or Java runtime.
- **A bundled formatter.** The plugin's zip carries the [bundled executables](#bundled-executables) in a `formatter`
  directory beside `lib`, one directory per platform, and the plugin runs the one for the computer. It makes the file
  executable first when unpacking the zip lost that permission. The Executable setting replaces it with any
  `kotlinformat` command, for another version or another platform.
- **Which files.** The plugin handles a file when its project's mode says so: automatically, when a `.kotlinformat` file
  applies to the file; always; or never. The automatic mode repeats the lookup of the command line, the nearest file in
  the directory or its parents up to the one that holds `.git`, through the IDE's virtual file system, so a config file
  created outside the IDE counts once the IDE has refreshed that directory. Neither mode handles a file that the config
  file excludes, by `exclude` or `formatScripts = false`. The plugin reads those two options itself, and reads them
  leniently: an option it can't make sense of leaves the file to the formatter, which reports the error. Every other
  file stays with the IDE's formatter: installing the plugin changes nothing in a project that hasn't adopted the
  formatter, and Reformat Code formats an excluded file in the IDE's own style.
- **Reformat Code** goes through the IDE's formatting service for whole documents. The IDE keeps formatting
  selections, changed lines and the code its refactorings touch with its own code style, because the formatter
  only formats whole files. An error, such as a syntax error or a version the config file doesn't allow, is shown
  as a notification and the text stays as it was.
- **Format on save** is an action on save of the plugin's own instead of the IDE's "Reformat code" action on save.
  That action formats through the service above, which the IDE runs in the background, so the save finishes first
  and the formatted text is left unsaved. The IDE waits for the plugin's action and then saves. Its failures are
  only logged: saving a file that doesn't parse yet must not raise a notification each time.

## Testing

- **Fixtures** in `rust/tests/fixtures`: each `<name>.input.kt` must format to `<name>.expected.kt`, the
  expected file must be unchanged by formatting, and it must still format to itself after its whitespace is randomly
  perturbed outside fallbacks and the indentation of lines that start block comments keeping their shape. A
  `<name>.kotlinformat` file next to a fixture sets its options, in the format of a [config file](#config-file).
  Fixtures with comments inserted at random places must format without an error, to output that formatting leaves
  unchanged.
- **Corpus**: the `corpus` example, `cargo run --release --locked --manifest-path rust/Cargo.toml --example corpus --
  <dir>...`, formats every Kotlin file under the given directories, with the default options and again with
  `maxLineLength = 60`, and fails on any error, structure change or non-idempotent output. The narrow pass breaks far
  more lines than real code does at the default width, so it finds layout decisions that don't survive a second pass.
- **Syntax trees**: the `compare_trees` example compares our trees with the compiler's, see [Syntax tree](#syntax-tree).
  `rust/tests/fixtures/trees` holds code whose tree is easy to get wrong. CI runs it on the fixtures and on
  kotlinx.coroutines.
