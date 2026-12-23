use crate::{builder::*, doc::*, text::ws_char};
enum Block<'a> {
    Blank,
    Pre(&'a str),
    Para {
        prefix: String,
        hang: usize,
        tag: bool,
        list: bool,
        text: String,
    },
}
fn blank_str(s: &str) -> bool {
    s.trim_matches(ws_char).is_empty()
}
fn drop_chars(s: &str, n: usize) -> &str {
    s.char_indices().nth(n).map_or("", |(i, _)| &s[i..])
}
fn rx_ws(c: char) -> bool {
    matches!(c, ' ' | '\t' | '\n' | '\u{b}' | '\u{c}' | '\r')
}
fn is_heading(s: &str) -> bool {
    let n = s.bytes().take_while(|&b| b == b'#').count();
    (1..=6).contains(&n) && s[n..].chars().next().is_none_or(rx_ws)
}
fn is_tag(s: &str) -> bool {
    s.strip_prefix('@')
        .and_then(|r| r.chars().next())
        .is_some_and(|c| c.is_ascii_alphanumeric() || c == '_')
}
fn is_rule(s: &str) -> bool {
    let Some(f) = s.chars().next().filter(|c| matches!(c, '-' | '*' | '_')) else {
        return false;
    };
    s.chars().all(|c| c == f || rx_ws(c)) && s.chars().filter(|&c| c == f).count() >= 3
}
fn list_marker(s: &str) -> Option<(usize, usize)> {
    let b = s.as_bytes();
    let m = match b.first()? {
        b'-' | b'*' | b'+' => 1,
        b'0'..=b'9' => {
            let n = b.iter().take_while(|c| c.is_ascii_digit()).count();
            if !matches!(b.get(n), Some(b'.' | b')')) {
                return None;
            }
            n + 1
        }
        _ => return None,
    };
    let ws = s[m..].chars().take_while(|&c| rx_ws(c)).count();
    (ws > 0).then_some((m, m + ws))
}
fn starts_block(w: &str) -> bool {
    match w.as_bytes()[0] {
        b'|' | b'>' => true,
        b'`' => w.starts_with("```"),
        b'~' => w.starts_with("~~~"),
        b'#' => is_heading(w),
        b'@' => is_tag(w),
        b'-' | b'*' | b'_' => is_rule(w) || list_marker(&format!("{w} ")).is_some(),
        b'+' | b'0'..=b'9' => list_marker(&format!("{w} ")).is_some(),
        _ => false,
    }
}
fn words(t: &str) -> Option<Vec<&str>> {
    let b = t.as_bytes();
    let (mut out, mut start, mut span, mut it) =
        (vec![], None, 0usize, t.char_indices().peekable());
    while let Some((i, c)) = it.next() {
        if c == '`' {
            let run = b[i..].iter().take_while(|&&x| x == b'`').count();
            for _ in 1..run {
                it.next();
            }
            span = if span == 0 {
                run
            } else if span == run {
                0
            } else {
                span
            };
            start.get_or_insert(i);
        } else if span == 0 && ws_char(c) {
            if let Some(s) = start.take() {
                out.push(&t[s..i])
            }
        } else {
            start.get_or_insert(i);
        }
    }
    if span != 0 {
        return None;
    }
    if let Some(s) = start {
        out.push(&t[s..])
    }
    Some(out)
}
fn lines(text: &str) -> Vec<&str> {
    let body = text.strip_prefix("/**").unwrap_or(text);
    let body = body.strip_suffix("*/").unwrap_or(body);
    let ts = |l: &'_ str| l.len() - l.trim_start_matches(ws_char).len();
    let starless = body
        .split('\n')
        .skip(1)
        .filter(|l| !blank_str(l) && !l.trim_start_matches(ws_char).starts_with('*'))
        .map(|l| l[..ts(l)].chars().count())
        .min()
        .unwrap_or(0);
    body.split('\n')
        .enumerate()
        .map(|(i, l)| {
            let t = l.trim_start_matches(ws_char);
            if i == 0 {
                l.trim_matches(ws_char)
            } else if let Some(r) = t.strip_prefix('*') {
                r.strip_prefix(' ').unwrap_or(r).trim_end_matches(ws_char)
            } else {
                drop_chars(l, starless).trim_end_matches(ws_char)
            }
        })
        .collect()
}
fn blocks<'a>(ls: Vec<&'a str>) -> Option<Vec<Block<'a>>> {
    let mut out: Vec<Block<'a>> = vec![];
    let (mut open, mut fence, mut in_list) = (false, None::<&str>, false);
    for l in ls {
        let t = l.trim_start_matches(ws_char);
        let indent = l[..l.len() - t.len()].chars().count();
        if let Some(f) = fence {
            open = false;
            out.push(Block::Pre(l));
            if t.starts_with(f) {
                fence = None
            }
            continue;
        }
        if t.is_empty() {
            if out.last().is_some_and(|b| !matches!(b, Block::Blank)) {
                open = false;
                out.push(Block::Blank)
            }
            continue;
        }
        if t.starts_with("```") || t.starts_with("~~~") {
            fence = Some(&t[..3]);
            open = false;
            out.push(Block::Pre(l));
            continue;
        }
        if indent >= 4 && !open {
            out.push(Block::Pre(l));
            continue;
        }
        if t.starts_with(['|', '>']) || is_heading(t) || is_rule(t) {
            in_list = false;
            open = false;
            out.push(Block::Pre(l));
            continue;
        }
        if is_tag(t) {
            in_list = false;
            open = true;
            out.push(Block::Para {
                prefix: String::new(),
                hang: 0,
                tag: true,
                list: false,
                text: t.to_string(),
            });
            continue;
        }
        if let Some((m, all)) = list_marker(t) {
            in_list = true;
            open = true;
            let prefix = format!("{}{} ", " ".repeat(indent), &t[..m]);
            out.push(Block::Para {
                hang: prefix.len(),
                prefix,
                tag: false,
                list: true,
                text: t[all..].to_string(),
            });
            continue;
        }
        if open && let Some(Block::Para { text, .. }) = out.last_mut() {
            text.push(' ');
            text.push_str(t);
            continue;
        }
        let p = if in_list { indent } else { 0 };
        if indent == 0 {
            in_list = false
        }
        open = true;
        out.push(Block::Para {
            prefix: " ".repeat(p),
            hang: p,
            tag: false,
            list: false,
            text: t.to_string(),
        });
    }
    if fence.is_some() {
        return None;
    }
    while matches!(out.last(), Some(Block::Blank)) {
        out.pop();
    }
    if let Some(i) = out
        .iter()
        .position(|b| matches!(b, Block::Para { tag: true, .. }))
        && i > 0
        && !matches!(out[i - 1], Block::Blank)
    {
        out.insert(i, Block::Blank)
    }
    Some(out)
}
impl<'a> Layout<'a> {
    pub fn kdoc(&self, text: &'a str) -> Option<DocRef<'a>> {
        let d = self.docs;
        if !text.starts_with("/**")
            || text.starts_with("/***")
            || text.ends_with("**/")
            || text.len() < 5
        {
            return None;
        }
        let bs = blocks(lines(text))?;
        let mut all = vec![];
        for b in &bs {
            all.push(match b {
                Block::Para { text, .. } => {
                    let w = words(text)?;
                    if w.is_empty() {
                        return None;
                    }
                    w
                }
                _ => vec![],
            })
        }
        if bs.is_empty() {
            return Some(d.text("/** */"));
        }
        let mut p = self.vec();
        p.push(d.text("/**"));
        for (b, w) in bs.iter().zip(&all) {
            p.push(hard());
            match b {
                Block::Blank => p.push(d.text(" *")),
                Block::Pre(l) => p.push(if l.is_empty() {
                    d.text(" *")
                } else {
                    d.join(&[" * ", l])
                }),
                Block::Para { prefix, hang, .. } => {
                    let mut units: Vec<std::borrow::Cow<str>> = vec![w[0].into()];
                    for x in &w[1..] {
                        if starts_block(x) {
                            let l = units.last_mut().unwrap().to_mut();
                            l.push(' ');
                            l.push_str(x)
                        } else {
                            units.push((*x).into())
                        }
                    }
                    p.push(d.join(&[" * ", prefix, &units[0]]));
                    let br = d.cat(&[hard(), d.join(&[" * ", &" ".repeat(*hang)])]);
                    for u in &units[1..] {
                        let m = d.join(&[" ", u]);
                        let DocKind::Text(s) = m.kind else {
                            unreachable!()
                        };
                        p.push(d.fits(m, space(), br));
                        p.push(d.text(&s[1..]))
                    }
                }
            }
        }
        p.push(hard());
        p.push(d.text(" */"));
        let multi = d.at_line(d.slice(p.into_bump_slice()));
        if bs.len() != 1 || !matches!(bs[0], Block::Para { list: false, .. }) {
            return Some(multi);
        }
        let one = d.join(&["/** ", &all[0].join(" "), " */"]);
        Some(d.fits(one, one, multi))
    }
}
