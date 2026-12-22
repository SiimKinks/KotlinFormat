use kotlinformat::{config::Settings, format::format};
use std::{fs, path::Path};
#[test]
fn repository_fixtures() {
    let root = Path::new("../core/src/test/resources/fixtures");
    let mut failures = vec![];
    let mut bump = bumpalo::Bump::new();
    let mut count = 0;
    for entry in fs::read_dir(root).unwrap() {
        let path = entry.unwrap().path();
        let file = path.file_name().unwrap().to_str().unwrap();
        let Some((name, ext)) = file.split_once(".input.") else {
            continue;
        };
        let input = fs::read_to_string(&path).unwrap();
        let expected = fs::read_to_string(root.join(format!("{name}.expected.{ext}"))).unwrap();
        let config = root.join(format!("{name}.kotlinformat"));
        let cfg = if config.exists() {
            Settings::read(&config).unwrap().cfg
        } else {
            Default::default()
        };
        count += 1;
        for (label, src) in [("input", &input), ("idempotence", &expected)] {
            match format(src, ext == "kts", &cfg, &mut bump) {
                Err(e) => failures.push(format!("{name} {label}: {e}")),
                Ok(got) if got != expected => {
                    let i = got
                        .lines()
                        .zip(expected.lines())
                        .take_while(|(a, b)| a == b)
                        .count();
                    failures.push(format!(
                        "{name} {label} line {}: {:?} expected {:?}",
                        i + 1,
                        got.lines().nth(i),
                        expected.lines().nth(i)
                    ))
                }
                _ => (),
            }
        }
    }
    failures.sort();
    assert!(count > 0);
    assert!(
        failures.is_empty(),
        "{} failures across {count} fixtures\n{}",
        failures.len(),
        failures.join("\n")
    );
}
#[test]
fn rejects_broken_syntax_without_rewriting_it() {
    use kotlinformat::format::Failure;
    for src in [
        "fun f( {\n}\n",
        "fun f() {\n  val x = \n}\n",
        "fun f() { list.map { it + } }",
        "fun f() { run { run { a(, ) } } }",
        "class A { fun g() = listOf(1).map { x -> if (x) } }",
        "fun f() { if (a) {",
        "fun f() { g(; }\nfun h() {}",
        "fun f() { val s = \"\u{24}{ { a + } }\" }",
        "val x = { a -> { b -> c( } }",
        "fun f() { } }",
        "fun f() { when (x) { 1 -> } }",
        "fun f() { g( ",
        "fun f() { g(a, ",
    ] {
        assert!(
            matches!(
                format(src, false, &Default::default(), &mut bumpalo::Bump::new()),
                Err(Failure::Syntax(_))
            ),
            "{src}"
        )
    }
}
