use crate::{builder::*, equiv, printer::Printer, rules::*, tree::*};
use bumpalo::Bump;
use std::rc::Rc;

pub fn parse(text: &str, script: bool) -> Result<Rc<Tree>, Failure> {
    crate::parser::parse(text, script).map(Rc::new)
}
fn t(tree: &Tree, script: bool) -> T<'_> {
    T {
        t: tree,
        src: tree.text(),
        script,
    }
}
fn comments(t: T) -> Vec<String> {
    t.t.find_kinds(
        0,
        [],
        [
            K::DOC_COMMENT,
            K::EOL_COMMENT,
            K::BLOCK_COMMENT,
            K::SHEBANG_COMMENT,
        ],
    )
    .map(|c| crate::call::collapse(t.text(c).trim_matches(ws_char)))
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
#[derive(Debug)]
pub enum Failure {
    Syntax(String),
    Internal(String),
}
impl From<String> for Failure {
    fn from(s: String) -> Self {
        Self::Internal(s)
    }
}
impl std::fmt::Display for Failure {
    fn fmt(&self, f: &mut std::fmt::Formatter) -> std::fmt::Result {
        match self {
            Self::Syntax(s) | Self::Internal(s) => f.write_str(s),
        }
    }
}
pub fn rewrite(source: &str, script: bool, cfg: &Config) -> Result<Rc<Tree>, Failure> {
    let d = dedent(source);
    let mut tree = match parse(d.as_deref().unwrap_or(source), script) {
        Err(Failure::Syntax(_)) if d.is_some() => parse(source, script)?,
        other => other?,
    };
    let mut rules = RULES.to_vec();
    if !cfg.explicit_api {
        rules.push(("redundantPublic", redundant_public))
    }
    rules.retain(|(id, _)| !cfg.disabled.iter().any(|x| x == id));
    let mut keys: Option<Vec<String>> = None;
    let (mut unchanged, mut pass) = (0, 1);
    let mut edits = vec![];
    while unchanged < rules.len() {
        for &(id, rule) in &rules {
            if unchanged == rules.len() {
                break;
            }
            edits.clear();
            if id == "redundantType" {
                remove_types(
                    t(&tree, script),
                    &mut edits,
                    cfg.explicit_api,
                    cfg.inference,
                )
            } else {
                rule(t(&tree, script), &mut edits)
            }
            if edits.is_empty() {
                unchanged += 1;
                continue;
            }
            let text = apply(tree.text(), &mut edits);
            if text == tree.text() {
                unchanged += 1;
                continue;
            }
            if pass == 10 {
                return Err(format!("{id} still made edits after 10 passes").into());
            }
            let next = parse(&text, script)
                .map_err(|m| format!("{id} produced code that does not parse ({m})"))?;
            let before = keys.take().unwrap_or_else(|| comments(t(&tree, script)));
            let after = comments(t(&next, script));
            if before != after {
                return Err(format!("{id} removed or changed a comment").into());
            }
            keys = Some(after);
            tree = next;
            unchanged = 0;
        }
        pass += 1;
    }
    Ok(tree)
}
pub fn format(
    source: &str,
    script: bool,
    cfg: &Config,
    bump: &mut Bump,
) -> Result<String, Failure> {
    let norm = source.strip_prefix('\u{feff}').unwrap_or(source);
    let norm = if norm.as_bytes().contains(&b'\r') {
        std::borrow::Cow::Owned(norm.replace("\r\n", "\n").replace('\r', "\n"))
    } else {
        norm.into()
    };
    let rewritten = rewrite(&norm, script, cfg)?;
    let mut cur = rewritten.clone();
    for _ in 0..32 {
        bump.reset();
        let (text, again, kdoc) = {
            let mut b = B::new(t(&cur, script), bump, cfg);
            let doc = b.build();
            let mut p = Printer::new(
                cfg.max,
                b.groups,
                b.marks,
                cur.text().len() + cur.text().len() / 8 + 64,
            );
            p.print(doc);
            let again = b.brace_groups.iter().any(|&g| p.broke(g));
            (p.out, again, b.kdoc_after_code)
        };
        if Rc::ptr_eq(&cur, &rewritten) && text == rewritten.text() {
            return Ok(text);
        }
        let out = if text == cur.text() {
            cur.clone()
        } else {
            parse(&text, script).map_err(|m| format!("output does not parse: {m}"))?
        };
        let moved = |x: &Tree| {
            let t = t(x, script);
            t.t.find_kinds(0, [], [K::DOC_COMMENT])
                .filter(|&d| !t.starts_line(d))
                .count()
        };
        if again || (kdoc && moved(&out) < moved(&cur)) {
            cur = out;
            continue;
        }
        if let Some(d) = equiv::difference(t(&rewritten, script), t(&out, script)) {
            return Err(format!("output not equivalent: {d}").into());
        }
        return Ok(text);
    }
    Err(Failure::Internal("layout did not converge".into()))
}
