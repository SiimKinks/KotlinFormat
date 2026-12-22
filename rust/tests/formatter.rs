use bumpalo::Bump;
use kotlinformat::{
    builder::{Config, Inference},
    format::{Failure, format},
};

fn formatted(source: &str, cfg: &Config) -> String {
    format(source, false, cfg, &mut Bump::new()).unwrap()
}
fn failure(source: &str) -> String {
    match format(source, false, &Config::default(), &mut Bump::new()) {
        Ok(output) => format!("formatted to {output}"),
        Err(Failure::Syntax(message)) => format!("syntax error at {message}"),
        Err(failure) => failure.to_string(),
    }
}
fn assert_formats(cfg: &Config, cases: &[(&str, &str, &str)]) {
    let actual: Vec<_> = cases
        .iter()
        .map(|&(label, source, _)| (label, formatted(source, cfg)))
        .collect();
    let expected: Vec<_> = cases
        .iter()
        .map(|&(label, _, expected)| (label, expected.to_string()))
        .collect();
    assert_eq!(actual, expected);
}
fn disabling(rule: &str) -> Config {
    Config {
        disabled: vec![rule.into()],
        ..Default::default()
    }
}

#[test]
fn syntax_errors_are_reported_at_their_input_position() {
    let cases = [
        ("unindented", "fun f( {\n}\n", "1:8"),
        ("indented", "  fun f( {\n}\n", "1:10"),
        ("after a byte order mark", "\u{feff}fun f( {\n}\n", "1:8"),
        ("function body", "fun f() {\n  val x = \n}\n", "3:1"),
        ("lambda", "fun f() {\n  list.map { it + }\n}\n", "2:19"),
        (
            "nested lambdas",
            "fun f() {\n  run {\n    run { a(, ) }\n  }\n}\n",
            "3:13",
        ),
        (
            "expression body lambda",
            "class A {\n  fun g() = listOf(1).map { x -> if (x) }\n}\n",
            "2:41",
        ),
        ("unclosed block", "fun f() {\n  if (a) {\n", "3:1"),
        (
            "before a later declaration",
            "fun f() { g(; }\nfun h() {}\n",
            "1:13",
        ),
        (
            "string template",
            "fun f() {\n  val s = \"${ { a + } }\"\n}\n",
            "2:21",
        ),
        ("lambda in lambda", "val x = { a -> { b -> c( } }\n", "1:26"),
        ("extra brace", "fun f() { } }\n", "1:13"),
        ("when entry", "fun f() { when (x) { 1 -> } }\n", "1:27"),
        ("truncated argument list", "fun f() {\n  g(\n    ", "3:5"),
        (
            "truncated after an argument",
            "fun f() {\n  g(a,\n  ",
            "3:3",
        ),
    ];
    assert_eq!(
        cases.map(|(label, source, _)| (label, failure(source))),
        cases.map(|(label, _, position)| (
            label,
            format!("syntax error at {position}: unexpected syntax")
        ))
    );
}

#[test]
fn unparseable_output_is_reported_as_an_internal_error() {
    assert_eq!(
        failure("fun f() { if (a) while (x()); else y() }\n"),
        "Internal formatter error, file left unchanged: output does not parse: 2:22: unexpected syntax"
    );
}

#[test]
fn reindenting_the_whole_input_does_not_change_the_output() {
    let source = "/* file\n   start */\nfun f() {\n  /* first\n     second */\n  call(\n    a, /* after\n      code */\n    b\n  )\n}\n";
    let expected = "/* file\n   start */\nfun f() {\n  /* first\n     second */\n  call(\n    a, /* after\n      code */\n    b\n  )\n}\n";
    let outputs = [0, 3, 8].map(|indent| {
        let indented: String = source
            .lines()
            .map(|line| format!("{:indent$}{line}\n", ""))
            .collect();
        formatted(&indented, &Config::default())
    });
    assert_eq!(outputs, [expected; 3]);
}

#[test]
fn block_comment_continuation_lines_move_with_the_line_the_comment_starts_on() {
    let left_of_line =
        "class A {\n  /* opening\n  left of the line,\n  deeper\n  */\n  val a = 1\n}\n";
    assert_formats(
        &Config::default(),
        &[
            (
                "deeper than the line",
                "class A {
    fun f() {
        /* first
           second
             third */
        call() /* after
                  code */
    }
}
",
                "class A {
  fun f() {
    /* first
       second
         third */
    call() /* after
              code */
  }
}
",
            ),
            (
                "left of the line",
                "class A {\n        /* opening\n    left of the line,\n      deeper\n    */\n  val a = 1\n}\n",
                left_of_line,
            ),
            ("stays there", left_of_line, left_of_line),
        ],
    );
}

#[test]
fn line_endings_and_byte_order_marks_are_normalized() {
    assert_formats(
        &Config::default(),
        &[
            (
                "line endings",
                "val a = 1\r\nval b = 2\r\n",
                "val a = 1\nval b = 2\n",
            ),
            ("mark before code", "\u{feff}val a = 1\n", "val a = 1\n"),
            (
                "mark before indentation",
                "\u{feff}  val a = 1\n",
                "val a = 1\n",
            ),
            (
                "mark before a comment",
                "\u{feff}// a\nval a = 1\n",
                "// a\nval a = 1\n",
            ),
        ],
    );
}

#[test]
fn a_very_long_line_is_formatted() {
    let comment = format!("// {}\n", "x".repeat(3_000_000));
    assert!(
        formatted(&format!("{comment}val  a = 1\n"), &Config::default())
            == format!("{comment}val a = 1\n")
    );
}

#[test]
fn disabled_rules_leave_their_input_alone() {
    let cases = [
        ("sortImports", "import b.B\nimport a.A\n\nval x = A(B)\n"),
        ("redundantAnyBound", "fun <T : Any?> f() {}\n"),
        ("emptyAnnotationParentheses", "@Test()\nfun f() {}\n"),
        ("numberLiteralCase", "val a = listOf(0XFF, 1U, 1.5E3F)\n"),
        ("redundantPublic", "public class A\n"),
    ];
    let actual = cases.map(|(rule, source)| {
        let cfg = Config {
            explicit_api: false,
            ..disabling(rule)
        };
        (rule, formatted(source, &cfg))
    });
    assert_eq!(
        actual,
        cases.map(|(rule, source)| (rule, source.to_string()))
    );
}

#[test]
fn integer_literals_of_every_form_keep_a_declared_type_they_do_not_infer() {
    let cases = [
        ("UInt = 255u", ": UInt = 255u"),
        ("UInt = 0xFFu", ": UInt = 0xFFu"),
        ("UInt = 0b1U", ": UInt = 0b1u"),
        (
            "ULong = 0xFFFF_FFFF_FFFF_FFFFuL",
            ": ULong = 0xFFFF_FFFF_FFFF_FFFFuL",
        ),
        (
            "Long = 0x7FFF_FFFF_FFFF_FFFF",
            ": Long = 0x7FFF_FFFF_FFFF_FFFF",
        ),
        (
            "Long = 0x8000_0000_0000_0000",
            ": Long = 0x8000_0000_0000_0000",
        ),
        ("Int = 0x7FFF_FFFF", " = 0x7FFF_FFFF"),
        ("Long = 0x7FFF_FFFF_FFFF_FFFFL", " = 0x7FFF_FFFF_FFFF_FFFFL"),
    ];
    assert_eq!(
        cases.map(|(declared, _)| formatted(
            &format!("fun f() {{ val a: {declared} }}\n"),
            &Config::default()
        )),
        cases.map(|(_, expected)| format!("fun f() {{\n  val a{expected}\n}}\n"))
    );
}

#[test]
fn a_typed_getter_keeps_the_property_type_when_getter_types_are_not_removed() {
    let source = "class A {\n  private val max: Int get(): Int = 10\n}\n";
    assert_eq!(
        [Config::default(), disabling("redundantAccessorType")].map(|cfg| formatted(source, &cfg)),
        ["class A {\n  private val max get() = 10\n}\n", source]
    );
}

#[test]
fn type_inference_levels_remove_progressively_more_types() {
    let source = "class A {
  private val retries: Int = 3
  private val parser: Parser = Parser()
  private val names: List<String> = users.map(User::name)
  private val empty: List<String> = emptyList()
  private var state: State = Idle()
}
";
    let literals = source.replace("retries: Int", "retries");
    let named_calls = literals.replace("parser: Parser", "parser").replace(
        "empty: List<String> = emptyList()",
        "empty = emptyList<String>()",
    );
    let expressions = named_calls.replace("names: List<String>", "names");
    let levels = [
        Inference::Literals,
        Inference::NamedCalls,
        Inference::Expressions,
    ];
    assert_eq!(
        levels.map(|inference| formatted(
            source,
            &Config {
                inference,
                ..Default::default()
            }
        )),
        [literals, named_calls, expressions]
    );
}

#[test]
fn collection_factory_type_arguments_are_dropped_only_when_the_arguments_infer_them() {
    let source = "class A {
  private val ids: List<Int> = listOf(1, 2)
  private val longs: List<Long> = listOf(1, 2)
  private val users: List<User> = listOf(user)
  private val optional: List<User?> = listOf(user)
  private var current: MutableList<User> = mutableListOf(user)
}
";
    let named_calls = "class A {
  private val ids = listOf(1, 2)
  private val longs = listOf<Long>(1, 2)
  private val users = listOf<User>(user)
  private val optional = listOf<User?>(user)
  private var current = mutableListOf<User>(user)
}
";
    assert_eq!(
        [Inference::NamedCalls, Inference::Expressions].map(|inference| formatted(
            source,
            &Config {
                inference,
                ..Default::default()
            }
        )),
        [
            named_calls.to_string(),
            named_calls.replace("users = listOf<User>", "users = listOf"),
        ]
    );
}

#[test]
fn boolean_options_change_only_what_they_name() {
    let explicit_api = |explicit_api| Config {
        explicit_api,
        ..Default::default()
    };
    let trailing_commas = |trailing_commas| Config {
        trailing_commas,
        ..Default::default()
    };
    let range_spaces = |range_spaces| Config {
        range_spaces,
        ..Default::default()
    };
    let typed = "class A {\n  val retries: Int = 3\n}\n";
    let lists = "class Point(val x: Int, val y: Int,)\nfun single(a: Int,) = call(a, b,)\nfun named() = Point(x = 1, y = 2,)\n";
    let enums = "enum class A { B, C }\nenum class D { E, F, ; fun g() = E }\n";
    let ranges = "val digits = (0..9).toList()\nval tail = n + 1 ..< n + k\n";
    let cases = [
        ("explicit API", typed, explicit_api(true), typed),
        (
            "no explicit API",
            typed,
            explicit_api(false),
            "class A {\n  val retries = 3\n}\n",
        ),
        (
            "no trailing commas",
            lists,
            trailing_commas(false),
            "class Point(\n  val x: Int,\n  val y: Int\n)\n\nfun single(a: Int) = call(a, b)\n\nfun named() = Point(\n  x = 1,\n  y = 2\n)\n",
        ),
        (
            "trailing commas",
            lists,
            trailing_commas(true),
            "class Point(\n  val x: Int,\n  val y: Int,\n)\n\nfun single(a: Int) = call(a, b)\n\nfun named() = Point(\n  x = 1,\n  y = 2,\n)\n",
        ),
        (
            "no trailing commas in enums",
            enums,
            trailing_commas(false),
            "enum class A {\n  B,\n  C\n}\n\nenum class D {\n  E,\n  F;\n\n  fun g() = E\n}\n",
        ),
        (
            "trailing commas in enums",
            enums,
            trailing_commas(true),
            "enum class A {\n  B,\n  C,\n}\n\nenum class D {\n  E,\n  F,\n  ;\n\n  fun g() = E\n}\n",
        ),
        (
            "spaced ranges",
            ranges,
            range_spaces(true),
            "val digits = (0 .. 9).toList()\nval tail = n + 1 ..< n + k\n",
        ),
        (
            "tight ranges",
            ranges,
            range_spaces(false),
            "val digits = (0..9).toList()\nval tail = n + 1..<n + k\n",
        ),
    ];
    assert_eq!(
        cases
            .each_ref()
            .map(|(label, source, cfg, _)| (*label, formatted(source, cfg))),
        cases
            .each_ref()
            .map(|(label, _, _, expected)| (*label, expected.to_string()))
    );
}

#[test]
fn explicit_api_mode_keeps_every_public_modifier() {
    let counts = [
        ("redundant-public.input.kt", false),
        ("redundant-public-script.input.kts", true),
    ]
    .map(|(name, script)| {
        let source =
            std::fs::read_to_string(format!("../core/src/test/resources/fixtures/{name}")).unwrap();
        let output = format(&source, script, &Config::default(), &mut Bump::new()).unwrap();
        [source, output].map(|text| {
            text.split(|c: char| !c.is_alphanumeric() && c != '_')
                .filter(|word| *word == "public")
                .count()
        })
    });
    for [before, after] in counts {
        assert!(
            before > 0 && before == after,
            "{before} before, {after} after"
        )
    }
}
