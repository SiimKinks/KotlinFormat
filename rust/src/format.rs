use crate::{
    builder::*,
    config::Config,
    equiv,
    failure::Failure,
    printer::Printer,
    rules::*,
    text::{collapse, ws_char},
    tree::*,
};
use bumpalo::Bump;
use std::{ops::Range, rc::Rc};

pub fn parse(text: &str, script: bool) -> Result<Rc<Tree>, Failure> {
    crate::parser::parse(text, script).map(Rc::new)
}
fn comments(t: Syntax) -> Vec<String> {
    t.tree
        .find_kinds(
            0,
            [],
            [
                K::DOC_COMMENT,
                K::EOL_COMMENT,
                K::BLOCK_COMMENT,
                K::SHEBANG_COMMENT,
            ],
        )
        .map(|c| collapse(t.text(c).trim_matches(ws_char)))
        .collect()
}
fn dedent(s: &str) -> Option<String> {
    let ind = |at: usize| {
        s.as_bytes()[at..]
            .iter()
            .take_while(|&&b| b == b' ' || b == b'\t')
            .count()
    };
    let n = ind(0);
    if n == 0 {
        return None;
    }
    let mut starts = vec![0];
    if s[n..].starts_with("/*") {
        let b = s.as_bytes();
        let (mut i, mut depth) = (n, 0);
        while i < b.len() {
            if b[i..].starts_with(b"/*") {
                depth += 1;
                i += 2
            } else if b[i..].starts_with(b"*/") {
                depth -= 1;
                i += 2;
                if depth == 0 {
                    break;
                }
            } else {
                if b[i] == b'\n' {
                    starts.push(i + 1)
                }
                i += 1
            }
        }
    }
    let mut edits = starts
        .iter()
        .map(|&a| Edit {
            start: a,
            end: a + ind(a).min(n),
            rep: String::new(),
        })
        .collect();
    Some(apply(s, &mut edits))
}
pub type Rule<'r> = (&'r str, &'r dyn Fn(Syntax, &mut Vec<Edit>));
pub fn rewrite(source: &str, script: bool, cfg: &Config) -> Result<Rc<Tree>, Failure> {
    let enabled: Vec<_> = RULES
        .iter()
        .filter(|(id, _)| !cfg.disabled.iter().any(|x| x == id))
        .map(|&(id, rule)| {
            (id, move |t: Syntax, edits: &mut Vec<Edit>| {
                rule(t, cfg, edits)
            })
        })
        .collect();
    let rules: Vec<Rule> = enabled
        .iter()
        .map(|(id, rule)| -> Rule { (id, rule) })
        .collect();
    run_rules(source, script, &rules, 10)
}
pub fn run_rules(
    source: &str,
    script: bool,
    rules: &[Rule],
    max_passes: usize,
) -> Result<Rc<Tree>, Failure> {
    let d = dedent(source);
    let mut tree = match parse(d.as_deref().unwrap_or(source), script) {
        Err(Failure::Syntax(_)) if d.is_some() => parse(source, script)?,
        other => other?,
    };
    let mut keys: Option<Vec<String>> = None;
    let (mut unchanged, mut pass) = (0, 1);
    let mut edits = vec![];
    while unchanged < rules.len() {
        for &(id, rule) in rules {
            if unchanged == rules.len() {
                break;
            }
            edits.clear();
            rule(Syntax::new(&tree, script), &mut edits);
            if edits.is_empty() {
                unchanged += 1;
                continue;
            }
            let text = apply(tree.text(), &mut edits);
            if text == tree.text() {
                unchanged += 1;
                continue;
            }
            let fail =
                |message: String| Failure::Internal(format!("Rewrite rule '{id}' {message}"));
            if pass == max_passes {
                return Err(fail(format!("still made edits after {max_passes} passes")));
            }
            let next = parse(&text, script)
                .map_err(|m| fail(format!("produced code that does not parse ({m})")))?;
            let before = keys
                .take()
                .unwrap_or_else(|| comments(Syntax::new(&tree, script)));
            let after = comments(Syntax::new(&next, script));
            if before != after {
                return Err(fail("removed or changed a comment".into()));
            }
            keys = Some(after);
            tree = next;
            unchanged = 0;
        }
        pass += 1;
    }
    Ok(tree)
}
pub struct Formatted {
    pub text: String,
    pub rewritten: Rc<Tree>,
    pub fallbacks: Vec<(Range<usize>, K)>,
    pub anchored: Vec<Range<usize>>,
}
pub fn format(
    source: &str,
    script: bool,
    cfg: &Config,
    bump: &mut Bump,
) -> Result<String, Failure> {
    format_with_diagnostics(source, script, cfg, bump).map(|f| f.text)
}
pub fn format_with_diagnostics(
    source: &str,
    script: bool,
    cfg: &Config,
    bump: &mut Bump,
) -> Result<Formatted, Failure> {
    let norm = source.strip_prefix('\u{feff}').unwrap_or(source);
    let norm = if norm.as_bytes().contains(&b'\r') {
        std::borrow::Cow::Owned(norm.replace("\r\n", "\n").replace('\r', "\n"))
    } else {
        norm.into()
    };
    let rewritten = rewrite(&norm, script, cfg)?;
    let mut cur = rewritten.clone();
    let mut broken_sealed_types = NodeSet::default();
    let mut passes = 0;
    while passes < 32 {
        bump.reset();
        let (text, again, kdoc, fallbacks, anchored) = {
            let mut b = Layout::new(Syntax::new(&cur, script), bump, cfg);
            b.broken_sealed_types = std::mem::take(&mut broken_sealed_types);
            let doc = b.build();
            let mut p = Printer::new(
                cfg.max,
                b.groups,
                b.marks,
                cur.text().len() + cur.text().len() / 8 + 64,
            );
            p.print(doc);
            let (broken, inline): (Vec<_>, Vec<_>) =
                b.sealed_cases.iter().partition(|&&(_, g)| p.broke(g));
            let uneven: Vec<N> = broken
                .into_iter()
                .map(|(s, _)| s)
                .filter(|s| inline.iter().any(|(x, _)| x == s))
                .filter(|s| !b.broken_sealed_types.contains(s))
                .collect();
            if !uneven.is_empty() {
                broken_sealed_types = b.broken_sealed_types;
                broken_sealed_types.extend(uneven);
                continue;
            }
            let again = b.brace_groups.iter().any(|&g| p.broke(g));
            (p.out, again, b.kdoc_after_code, b.fallbacks, b.anchored)
        };
        passes += 1;
        let formatted = |text| Formatted {
            text,
            rewritten: rewritten.clone(),
            fallbacks,
            anchored,
        };
        if Rc::ptr_eq(&cur, &rewritten) && text == rewritten.text() {
            return Ok(formatted(text));
        }
        let out = if text == cur.text() {
            cur.clone()
        } else {
            parse(&text, script).map_err(|m| format!("output does not parse: {m}"))?
        };
        let line_starts = |x: &Tree| -> Vec<bool> {
            let t = Syntax::new(x, script);
            t.tree
                .find_kinds(0, [], [K::DOC_COMMENT])
                .map(|d| t.starts_line(d))
                .collect()
        };
        let moved_to_line_start = || {
            let (before, after) = (line_starts(&cur), line_starts(&out));
            before.iter().zip(after).any(|(&b, a)| a && !b)
        };
        if again || (kdoc && moved_to_line_start()) {
            cur = out;
            continue;
        }
        if let Some(d) =
            equiv::difference(Syntax::new(&rewritten, script), Syntax::new(&out, script))
        {
            return Err(format!("output not equivalent: {d}").into());
        }
        return Ok(formatted(text));
    }
    Err(Failure::Internal("layout did not converge".into()))
}
