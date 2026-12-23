use kotlinformat::{
    config::Config,
    failure::Failure,
    format::{Rule, parse, run_rules},
    rules::{Edit, RULES, apply},
    tree::{K, T},
};
use std::cell::RefCell;

fn edit(start: usize, end: usize, rep: &str) -> Edit {
    Edit {
        start,
        end,
        rep: rep.into(),
    }
}
fn replacing(old: &'static str, new: &'static str) -> impl Fn(T, &mut Vec<Edit>) {
    move |t, edits| {
        if let Some(at) = t.src.find(old)
            && !(new.contains(old) && t.src.contains(new))
        {
            edits.push(edit(at, at + old.len(), new))
        }
    }
}
fn semicolons(source: &str, script: bool) -> String {
    let tree = parse(source, script).unwrap();
    let mut edits = vec![];
    let (_, rule) = RULES
        .iter()
        .find(|(id, _)| *id == "redundantSemicolons")
        .unwrap();
    rule(
        T {
            t: &tree,
            src: source,
            script,
        },
        &Config::default(),
        &mut edits,
    );
    apply(source, &mut edits)
}
fn assert_semicolons(script: bool, cases: &[(&str, &str, &str)]) {
    let actual: Vec<_> = cases
        .iter()
        .map(|&(label, source, _)| (label, semicolons(source, script)))
        .collect();
    let expected: Vec<_> = cases
        .iter()
        .map(|&(label, _, expected)| (label, expected.to_string()))
        .collect();
    assert_eq!(actual, expected);
}
fn assert_kept(sources: &[&str]) {
    let actual: Vec<_> = sources.iter().map(|s| semicolons(s, false)).collect();
    assert_eq!(actual, sources);
}

#[test]
fn edits_apply_regardless_of_order() {
    let mut edits = vec![edit(6, 11, "there"), edit(0, 5, "hi")];
    assert_eq!(apply("hello world", &mut edits), "hi there");
}

#[test]
#[should_panic(expected = "overlapping edits")]
fn overlapping_edits_are_rejected() {
    apply("hello world", &mut vec![edit(0, 5, "a"), edit(4, 6, "b")]);
}

#[test]
fn failing_rules_are_reported_with_the_rule_id() {
    let unparseable = replacing("bar()", "bar(,)");
    let changed = replacing("note", "nope");
    let removed = replacing("/* note */ ", "");
    let added = replacing("bar()", "/* new */ bar()");
    let endless = |t: T, edits: &mut Vec<Edit>| {
        let (old, new) = if t.src.contains("bar()") {
            ("bar()", "baz()")
        } else {
            ("baz()", "bar()")
        };
        replacing(old, new)(t, edits)
    };
    let first = replacing("foo()", "foo(first, second)");
    let cases: [(&str, Rule, &str); 5] = [
        (
            "unparseable code",
            ("test", &unparseable),
            "produced code that does not parse (2:38: unexpected syntax)",
        ),
        (
            "changed comment",
            ("test", &changed),
            "removed or changed a comment",
        ),
        (
            "removed comment",
            ("test", &removed),
            "removed or changed a comment",
        ),
        (
            "added comment",
            ("test", &added),
            "removed or changed a comment",
        ),
        (
            "edits that never stop",
            ("test", &endless),
            "still made edits after 3 passes",
        ),
    ];
    let source = "  fun f() {\n  foo(); /* note */ bar()\n}\n";
    let messages = cases.map(|(label, rule, _)| {
        match run_rules(source, false, &[("first", &first), rule], 3) {
            Err(Failure::Internal(message)) => (label, message),
            _ => (label, "no internal failure".into()),
        }
    });
    assert_eq!(
        messages,
        cases.map(|(label, _, message)| (label, format!("Rewrite rule 'test' {message}")))
    );
}

#[test]
fn passes_repeat_until_every_rule_has_run_on_the_final_text_without_editing_it() {
    let runs = RefCell::new(vec![]);
    let recording = |id, old, new| {
        let runs = &runs;
        move |t: T, edits: &mut Vec<Edit>| {
            runs.borrow_mut().push(id);
            replacing(old, new)(t, edits)
        }
    };
    let first = recording("first", "second()", "third()");
    let second = recording("second", "first()", "second()");
    let untouched = recording("untouched", "missing()", "found()");
    let rules: [Rule; 3] = [
        ("first", &first),
        ("second", &second),
        ("untouched", &untouched),
    ];
    let cases = [
        (
            "edited again in the second pass",
            &rules[..],
            "fun f() {\n  first()\n}\n",
            "fun f() {\n  third()\n}\n",
            vec![
                "first",
                "second",
                "untouched",
                "first",
                "second",
                "untouched",
                "first",
            ],
        ),
        (
            "nothing to edit",
            &rules[..],
            "fun f() = Unit\n",
            "fun f() = Unit\n",
            vec!["first", "second", "untouched"],
        ),
        (
            "no rules",
            &[],
            "  fun f() = Unit\n",
            "fun f() = Unit\n",
            vec![],
        ),
    ];
    for (label, rules, source, expected, order) in cases {
        let tree = run_rules(source, false, rules, 10).unwrap();
        assert_eq!((tree.text(), runs.take()), (expected, order), "{label}");
    }
}

#[test]
fn semicolons_that_end_an_empty_body_stay() {
    assert_kept(&[
        "fun f() { if (a); y() }",
        "fun f() { if (a); else y() }",
        "fun f() { if (a) x() else ; y() }",
        "fun f() { while (x()); y() }",
        "fun f() { l@ while (x()); y() }",
        "fun f() { if (a) while (x()); y() }",
        "fun f() { if (a) for (i in l); else y() }",
    ]);
}

#[test]
fn semicolons_before_a_labeled_or_annotated_lambda_stay() {
    assert_kept(&[
        "fun f() { make(); l@{ kept() } }",
        "fun f() { make(); @A { kept() } }",
    ]);
}

#[test]
fn semicolons_before_else_are_removed() {
    assert_semicolons(
        false,
        &[
            (
                "statement",
                "fun f() { if (a) x(); else y() }",
                "fun f() { if (a) x() else y() }",
            ),
            (
                "chain",
                "fun f() { if (a) x();else if (b) y(); else z() }",
                "fun f() { if (a) x() else if (b) y() else z() }",
            ),
            (
                "block",
                "fun f() { if (a) { x() }; else y() }",
                "fun f() { if (a) { x() } else y() }",
            ),
            (
                "expression",
                "val v = if (a) b;else c",
                "val v = if (a) b else c",
            ),
        ],
    );
}

#[test]
fn semicolons_between_accessors_become_line_breaks_and_keep_both_accessors_on_the_property() {
    let cases = [
        (
            "same line",
            "var a = 0\n  get() = field + 1; set(value) { field = value }\n",
            "var a = 0\n  get() = field + 1\n set(value) { field = value }\n",
            2,
        ),
        (
            "own lines",
            "var a = 0\n  get() = field + 1;\n  set(value) { field = value }\n",
            "var a = 0\n  get() = field + 1\n  set(value) { field = value }\n",
            2,
        ),
        (
            "comment after",
            "var a = 0\n  get() = field + 1; // why\n  set(value) { field = value }\n",
            "var a = 0\n  get() = field + 1 // why\n  set(value) { field = value }\n",
            2,
        ),
        (
            "setter first",
            "var a = 0\n  set(value) = println(value); get() = 1\n",
            "var a = 0\n  set(value) = println(value)\n get() = 1\n",
            2,
        ),
        (
            "after the last accessor",
            "var a = 0\n  get() = field + 1;\nval b = 1\n",
            "var a = 0\n  get() = field + 1;\nval b = 1\n",
            1,
        ),
    ];
    let actual = cases.map(|(label, source, _, _)| {
        let text = semicolons(source, false);
        let tree = parse(&text, false).unwrap();
        let t = T {
            t: &tree,
            src: &text,
            script: false,
        };
        let property = t.of(0, K::PROPERTY).next().unwrap();
        let accessors = t.of(property, K::PROPERTY_ACCESSOR).count();
        (label, text, accessors)
    });
    assert_eq!(
        actual,
        cases.map(|(label, _, text, accessors)| (label, text.to_string(), accessors))
    );
}

#[test]
fn a_semicolon_alone_on_its_line_goes_with_the_line() {
    assert_semicolons(
        false,
        &[
            (
                "before a comment",
                "fun f() {\n  a()\n  ;\n  // note\n  b()\n}\n",
                "fun f() {\n  a()\n  // note\n  b()\n}\n",
            ),
            (
                "before a statement",
                "fun f() {\n  a()\n  ;\n  b()\n}\n",
                "fun f() {\n  a()\n  b()\n}\n",
            ),
            (
                "before the closing brace",
                "fun f() {\n  a()\n  ;\n}\n",
                "fun f() {\n  a()\n}\n",
            ),
            (
                "after a comment",
                "fun f() {\n  // note\n  ;\n  b()\n}\n",
                "fun f() {\n  // note\n  b()\n}\n",
            ),
            (
                "several lines",
                "fun f() {\n  a()\n  ;\n\t;\n  b()\n}\n",
                "fun f() {\n  a()\n  b()\n}\n",
            ),
            (
                "blank line before",
                "fun f() {\n  a()\n\n  ;\n  b()\n}\n",
                "fun f() {\n  a()\n\n  b()\n}\n",
            ),
            (
                "blank line after",
                "fun f() {\n  a()\n  ;\n\n  b()\n}\n",
                "fun f() {\n  a()\n\n  b()\n}\n",
            ),
            ("end of file", "val a = 1\n;", "val a = 1\n"),
            (
                "comment on its line",
                "fun f() {\n  a()\n  ; // note\n  b()\n}\n",
                "fun f() {\n  a()\n   // note\n  b()\n}\n",
            ),
            (
                "code on its line",
                "fun f() {\n  a()\n  ; b()\n}\n",
                "fun f() {\n  a()\n   b()\n}\n",
            ),
        ],
    );
}

#[test]
fn semicolons_between_top_level_declarations_go() {
    assert_semicolons(
        false,
        &[
            ("file start", ";\nval a = 1\n", "val a = 1\n"),
            ("file start before code", "; val a = 1\n", " val a = 1\n"),
            ("several at file start", ";\n;\nval a = 1\n", "val a = 1\n"),
            (
                "after a file comment",
                "// file\n;\nval a = 1\n",
                "// file\nval a = 1\n",
            ),
            (
                "after the package",
                "package a\n\n;\n\nimport b.C\n",
                "package a\n\n\nimport b.C\n",
            ),
            (
                "after the imports",
                "import b.C\n;\n;\nval a = C\n",
                "import b.C\nval a = C\n",
            ),
            (
                "between declarations",
                "fun f() {}\n;\nclass C;\nval a = 1\n",
                "fun f() {}\nclass C\nval a = 1\n",
            ),
            ("only a semicolon", ";\n", ""),
        ],
    );
}

#[test]
fn script_semicolons_between_statements_go() {
    assert_semicolons(
        true,
        &[
            ("file start", ";\nval a = 1\n", "val a = 1\n"),
            (
                "between statements",
                "val a = 1\n;\nprintln(a)\n;\n;\nval b = 2\n",
                "val a = 1\nprintln(a)\nval b = 2\n",
            ),
            (
                "before a parenthesis",
                "val a = 1\n;\n(a)\n",
                "val a = 1\n;\n(a)\n",
            ),
        ],
    );
}

#[test]
fn enum_semicolons_go_when_nothing_follows_them() {
    assert_semicolons(
        false,
        &[
            (
                "after the last entry",
                "enum class E { A; }",
                "enum class E { A }",
            ),
            (
                "after a trailing comma",
                "enum class E { A, B,; }",
                "enum class E { A, B, }",
            ),
            (
                "before members",
                "enum class E { A; fun f() {} }",
                "enum class E { A; fun f() {} }",
            ),
            (
                "no entries before members",
                "enum class E { ; fun f() {} }",
                "enum class E { ; fun f() {} }",
            ),
            ("no entries", "enum class E { ; }", "enum class E {  }"),
            (
                "after members",
                "enum class E { A; fun f() {}; ; }",
                "enum class E { A; fun f() {}\n  }",
            ),
        ],
    );
}

#[test]
fn when_entry_semicolons_go_unless_a_lambda_condition_follows() {
    assert_semicolons(
        false,
        &[
            (
                "between entries",
                "val v = when (x) { 1 -> a; else -> b }",
                "val v = when (x) { 1 -> a\n else -> b }",
            ),
            (
                "before the closing brace",
                "val v = when (x) { 1 -> a; }",
                "val v = when (x) { 1 -> a }",
            ),
            (
                "after a block body",
                "val v = when (x) { 1 -> { a }; else -> b }",
                "val v = when (x) { 1 -> { a }\n else -> b }",
            ),
            (
                "before a comment",
                "val v = when (x) { 1 -> a; // c\n  else -> b }",
                "val v = when (x) { 1 -> a // c\n  else -> b }",
            ),
            (
                "before an inline comment",
                "val v = when (x) { 1 -> a; /* c */ else -> b }",
                "val v = when (x) { 1 -> a\n /* c */ else -> b }",
            ),
            (
                "starting a line",
                "val v = when (x) {\n  1 -> a\n  ; else -> b\n}",
                "val v = when (x) {\n  1 -> a\n   else -> b\n}",
            ),
            (
                "before a lambda",
                "val v = when { a -> x(); { f } -> t }",
                "val v = when { a -> x(); { f } -> t }",
            ),
            (
                "before a labeled lambda",
                "val v = when { a -> x(); l@{ f } -> t }",
                "val v = when { a -> x(); l@{ f } -> t }",
            ),
            (
                "before an annotated lambda",
                "val v = when { a -> x(); @A { f } -> t }",
                "val v = when { a -> x(); @A { f } -> t }",
            ),
        ],
    );
}
