use super::{Config, Edits, edit};
use crate::{text::unquote, tree::*};
use std::collections::HashSet;

pub(super) fn sort_imports(t: Syntax, _: &Config, out: &mut Edits) {
    let Some(l) = t.import_list() else { return };
    let imports: Vec<N> = t.of(l, K::IMPORT_DIRECTIVE).collect();
    if imports.is_empty() || t.any_comment(l) {
        return;
    }
    let group = |i: N| {
        if t.has(i, K::IMPORT_ALIAS) {
            4
        } else {
            let p = format!(
                "{}.",
                t.expr(i)
                    .and_then(|r| t.qualified_name(r))
                    .unwrap_or("null".into())
            );
            ["java.", "javax.", "kotlin."]
                .iter()
                .position(|x| p.starts_with(x))
                .map_or(0, |i| i + 1)
        }
    };
    let cur: Vec<std::borrow::Cow<str>> = imports
        .iter()
        .map(|&i| {
            if t.text(i).starts_with("import ")
                && t.text(i)
                    .bytes()
                    .filter(|b| b.is_ascii_whitespace())
                    .count()
                    == 1
            {
                t.text(i).into()
            } else {
                t.compact_text(i).into()
            }
        })
        .collect();
    let mut sorted: Vec<(usize, &str)> = imports
        .iter()
        .zip(&cur)
        .map(|(&i, s)| (group(i), &**s))
        .collect();
    sorted.sort();
    sorted.dedup();
    if sorted.len() == cur.len() && sorted.iter().zip(&cur).all(|(a, b)| a.1 == b) {
        return;
    }
    out.push(edit(
        t.start(l),
        t.end(l),
        sorted.iter().map(|s| s.1).collect::<Vec<_>>().join("\n"),
    ));
}
fn implicit_name(s: &str) -> bool {
    matches!(
        s,
        "assign"
            | "compareTo"
            | "contains"
            | "dec"
            | "div"
            | "divAssign"
            | "equals"
            | "get"
            | "getValue"
            | "hasNext"
            | "inc"
            | "invoke"
            | "iterator"
            | "minus"
            | "minusAssign"
            | "next"
            | "not"
            | "of"
            | "plus"
            | "plusAssign"
            | "provideDelegate"
            | "rangeTo"
            | "rangeUntil"
            | "rem"
            | "remAssign"
            | "set"
            | "setValue"
            | "times"
            | "timesAssign"
            | "unaryMinus"
            | "unaryPlus"
    ) || s
        .strip_prefix("component")
        .is_some_and(|d| !d.is_empty() && d.bytes().all(|b| b.is_ascii_digit()))
}
pub(super) fn unused_imports(t: Syntax, _: &Config, out: &mut Edits) {
    let Some(l) = t.import_list() else { return };
    let imports: Vec<N> = t.of(l, K::IMPORT_DIRECTIVE).collect();
    if imports.is_empty() || t.any_comment(l) {
        return;
    }
    let names: Vec<Option<(&str, Option<&str>)>> = imports
        .iter()
        .map(|&i| {
            if t.has(i, K::MUL) {
                return None;
            }
            let o = t.expr(i).and_then(|r| t.last_name(r))?;
            let a = t.import_alias(i);
            (!implicit_name(o) && !a.is_some_and(implicit_name)).then_some((o, a))
        })
        .collect();
    let cand: HashSet<&str> = names
        .iter()
        .flatten()
        .flat_map(|n| std::iter::once(n.0).chain(n.1))
        .collect();
    if cand.is_empty() {
        return;
    }
    let lens = cand.iter().fold(0u64, |m, c| m | 1 << c.len().min(63));
    let mut used: HashSet<&str> = HashSet::new();
    let header = t.all(l);
    let package = t.find(0, K::PACKAGE_DIRECTIVE).map_or(0..0, |p| t.all(p));
    for i in t.tree.find_kinds(0, [], [K::IDENTIFIER]) {
        if header.contains(&i) || package.contains(&i) {
            continue;
        }
        let s = unquote(t.text(i));
        if lens & 1 << s.len().min(63) != 0 && cand.contains(s) {
            used.insert(s);
            if used.len() == cand.len() {
                return;
            }
        }
    }
    let unused = |used: &HashSet<&str>| -> Vec<bool> {
        names
            .iter()
            .map(|n| {
                n.is_some_and(|(o, a)| !used.contains(o) && !a.is_some_and(|a| used.contains(a)))
            })
            .collect()
    };
    let mut u = unused(&used);
    if !u.contains(&true) {
        return;
    }
    for d in t.tree.find_kinds(0, [], [K::DOC_COMMENT]) {
        let s = t.text(d);
        for w in s.split(|c: char| !(c.is_alphanumeric() || c == '_')) {
            if cand.contains(w) {
                used.insert(w);
            }
        }
        for w in s.split('\n') {
            for q in w.split('`') {
                if cand.contains(q) {
                    used.insert(q);
                }
            }
        }
    }
    u = unused(&used);
    let last = imports.len() - 1;
    let mut i = 0;
    while i <= last {
        if !u[i] {
            i += 1;
            continue;
        }
        let first = i;
        while i <= last && u[i] {
            i += 1
        }
        let z = i - 1;
        out.push(edit(
            if z == last && first > 0 {
                t.end(imports[first - 1])
            } else {
                t.start(imports[first])
            },
            if z == last {
                t.end(imports[last])
            } else {
                t.start(imports[z + 1])
            },
            "",
        ));
    }
}
