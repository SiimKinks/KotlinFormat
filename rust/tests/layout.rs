use bumpalo::Bump;
use kotlinformat::{
    doc::{DocArena, DocRef, blank, hard, line, soft},
    equiv::difference,
    format::parse,
    printer::Printer,
    text::collapse,
    tree::Syntax,
};

fn print(max: i32, doc: DocRef) -> String {
    let mut printer = Printer::new(max, 0, 0, 0);
    printer.print(doc);
    printer.out
}

#[test]
fn groups_break_every_line_only_when_they_do_not_fit() {
    let bump = Bump::new();
    let d = DocArena(&bump);
    let call = d.group(&[
        d.text("foo("),
        d.indent(4, &[soft(), d.text("first,"), line(), d.text("second")]),
        soft(),
        d.text(")"),
    ]);
    let with_hard_line = d.group(&[d.text("a"), line(), d.text("b"), hard(), d.text("c")]);
    let with_blank_line = d.indent(2, &[d.text("a"), blank(), d.text("b")]);
    assert_eq!(
        [
            print(40, call),
            print(10, call),
            print(100, with_hard_line),
            print(100, with_blank_line),
        ],
        [
            "foo(first, second)",
            "foo(\n    first,\n    second\n)",
            "a\nb\nc",
            "a\n\n  b",
        ]
    );
}

#[test]
fn whitespace_runs_collapse_to_one_space() {
    let cases = [
        ("empty", "", ""),
        ("single spaces", " a b ", " a b "),
        ("two spaces", "a  b", "a b"),
        ("tab", "a\tb", "a b"),
        ("line break and indent", "a\n  b", "a b"),
        ("vertical tab", "a\u{b}b", "a b"),
        ("form feed", "a\u{c}b", "a b"),
        ("carriage return", "a\rb", "a b"),
        ("mixed run at the edges", "  a \r\n b\t", " a b "),
        ("no-break space", "a\u{a0} b", "a\u{a0} b"),
    ];
    assert_eq!(
        cases.map(|(label, text, _)| (label, collapse(text))),
        cases.map(|(label, _, collapsed)| (label, collapsed.to_string()))
    );
}

#[test]
fn trees_are_equivalent_only_when_nothing_but_layout_differs() {
    let cases = [
        (
            "whitespace",
            "fun f() = a +\n  b\n",
            "fun f() =\n    a + b",
            true,
        ),
        (
            "line break that splits an expression",
            "fun f() {\n  a +\n  b\n}\n",
            "fun f() {\n  a\n  + b\n}\n",
            false,
        ),
        (
            "braces around a single statement",
            "fun f() {\n  if (a) b() else c()\n}\n",
            "fun f() {\n  if (a) {\n    b()\n  } else {\n    c()\n  }\n}\n",
            true,
        ),
        (
            "braces around more than one statement",
            "fun f() {\n  if (a) b()\n  c()\n}\n",
            "fun f() {\n  if (a) {\n    b()\n    c()\n  }\n}\n",
            false,
        ),
        (
            "comment moved above its annotation",
            "@A // why\nfun f() {}\n",
            "// why\n@A\nfun f() {}\n",
            true,
        ),
        (
            "changed comment next to an annotation",
            "@A // why\nfun f() {}\n",
            "// because\n@A\nfun f() {}\n",
            false,
        ),
        (
            "comment moves into the next statement",
            "fun f() {\n  val a = 1 /* a */\n  if (x) /* b */ g()\n}",
            "fun f() {\n  val a = 1\n  if (x) { /* b */ g() /* a */ }\n}",
            false,
        ),
    ];
    let equivalent = cases.map(|(label, before, after, _)| {
        let trees = [before, after].map(|source| parse(source, false).unwrap());
        let [before, after] = [&trees[0], &trees[1]].map(|tree| Syntax::new(tree, false));
        (label, difference(before, after).is_none())
    });
    assert_eq!(
        equivalent,
        cases.map(|(label, _, _, expected)| (label, expected))
    );
}
