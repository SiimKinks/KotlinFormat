// compare_trees <source dir>: compares the parser's trees with the compiler's, read from stdin.
use kotlinformat::{format::parse, tree::*};
use std::path::PathBuf;
fn normalize(kind: &str, start: usize, end: usize, src: &[u16]) -> Option<String> {
    let space = |i: usize| matches!(src[i], 9 | 10 | 32);
    let (mut a, mut b) = (start, end);
    if matches!(kind, "BLOCK" | "SCRIPT") {
        while a < b && space(a) {
            a += 1
        }
        while a < b && space(b - 1) {
            b -= 1
        }
    }
    match kind {
        _ if a == b => None,
        "LITERAL_STRING_TEMPLATE_ENTRY"
        | "ESCAPE_STRING_TEMPLATE_ENTRY"
        | "STRING_INTERPOLATION_PREFIX" => None,
        "VALUE_PARAMETER" => Some(format!("{kind}:{a}")),
        _ => Some(format!("{kind}:{a}:{b}")),
    }
}
fn main() {
    let root = PathBuf::from(std::env::args_os().nth(1).expect("source directory"));
    let (mut count, mut bad) = (0, 0);
    for line in std::io::stdin().lines() {
        let line = line.unwrap();
        let (file, compiler) = line.split_once('\t').unwrap();
        let src = std::fs::read_to_string(root.join(file))
            .unwrap()
            .replace("\r\n", "\n");
        let src = src.strip_prefix('\u{feff}').unwrap_or(&src);
        let script = file.ends_with(".kts");
        count += 1;
        let tree = match (parse(src, script), compiler) {
            (Err(_), "ERR") => continue,
            (Ok(_), "ERR") => {
                bad += 1;
                println!("{file}: accepts a file the compiler rejects");
                continue;
            }
            (Err(e), _) => {
                bad += 1;
                println!("{file}:{e}");
                continue;
            }
            (Ok(tree), _) => tree,
        };
        let units: Vec<u16> = src.encode_utf16().collect();
        let mut offsets = vec![0; src.len() + 1];
        let mut offset = 0;
        for (i, c) in src.char_indices() {
            offsets[i] = offset;
            offset += c.len_utf16()
        }
        offsets[src.len()] = offset;
        let t = T {
            t: &tree,
            src,
            script,
        };
        let actual = t
            .all(0)
            .skip(1)
            .filter(|&n| !tree.is_token(n) || is_comment(t.kind(n)))
            .filter_map(|n| {
                let kind = match t.kind(n) {
                    k if is_comment(k) => "COMMENT".into(),
                    K::FUN => "FUNCTION".into(),
                    K::WHEN_CONDITION_EXPRESSION => "WHEN_CONDITION_WITH_EXPRESSION".into(),
                    K::SAFE_ACCESS_EXPRESSION if t.has(n, K::ERROR_SAFE_ACCESS) => {
                        "ERROR_SAFE_ACCESS_EXPRESSION".into()
                    }
                    k => format!("{k:?}"),
                };
                normalize(&kind, offsets[t.start(n)], offsets[t.end(n)], &units)
            });
        let expected = compiler.split_whitespace().filter_map(|node| {
            let mut parts = node.split(':');
            let kind = parts.next().unwrap();
            let mut number = || parts.next().unwrap().parse().unwrap();
            normalize(kind, number(), number(), &units)
        });
        let end = || Some("the end".to_owned());
        let difference = expected
            .map(Some)
            .chain([None])
            .zip(actual.map(Some).chain([None]))
            .find(|(a, b)| a != b);
        if let Some((a, b)) = difference {
            bad += 1;
            println!(
                "{file}: expected {} but was {}",
                a.or_else(end).unwrap(),
                b.or_else(end).unwrap()
            )
        }
    }
    println!("{count} files, {bad} differences");
    if count == 0 || bad != 0 {
        std::process::exit(1)
    }
}
