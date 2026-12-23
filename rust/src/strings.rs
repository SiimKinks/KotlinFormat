use crate::{
    builder::*,
    doc::*,
    text::{has_nl, ws_char},
    tree::*,
};
#[derive(Clone, Copy)]
enum Part<'a> {
    Text(&'a str),
    Entry(N),
}
fn blank_line(l: &[Part]) -> bool {
    l.iter()
        .all(|p| matches!(p, Part::Text(s) if s.trim_matches(ws_char).is_empty()))
}
fn drop_ws(s: &str, n: usize) -> &str {
    s.char_indices().nth(n).map_or("", |(i, _)| &s[i..])
}
impl<'a> Layout<'a> {
    pub fn string(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let raw = self
            .first(n)
            .is_some_and(|q| self.kind(q) == K::OPEN_QUOTE && self.text(q).len() == 3);
        if raw
            && let Some(trim) = self.raw_string_trim(n)
            && let Some(d) = self.trimmed_raw(n, trim == "trimMargin")?
        {
            return Ok(d);
        }
        self.plain(n)
    }
    fn trimmed_raw(&mut self, n: N, margin: bool) -> LayoutResult<Option<DocRef<'a>>> {
        let d = self.docs;
        let c = self.list(n);
        if self.kind(c[0]) != K::OPEN_QUOTE || self.kind(*c.last().unwrap()) != K::CLOSING_QUOTE {
            return Ok(None);
        }
        let mut lines: Vec<Vec<Part<'a>>> = vec![vec![]];
        for &x in &c[1..c.len() - 1] {
            let t = self.syntax.text(x);
            if self.kind(x) == K::LITERAL_STRING_TEMPLATE_ENTRY {
                for (i, part) in t.split('\n').enumerate() {
                    if i > 0 {
                        lines.push(vec![])
                    }
                    if !part.is_empty() {
                        lines.last_mut().unwrap().push(Part::Text(part))
                    }
                }
            } else if !margin || has_nl(t) {
                return Ok(None);
            } else {
                lines.last_mut().unwrap().push(Part::Entry(x))
            }
        }
        if lines.len() < 3 || !blank_line(&lines[0]) || !blank_line(lines.last().unwrap()) {
            return Ok(None);
        }
        let content = &lines[1..lines.len() - 1];
        let mut indents = vec![];
        for l in content {
            let lead = match l.first() {
                Some(Part::Text(s)) => *s,
                _ => "",
            };
            let ws = &lead[..lead.len() - lead.trim_start_matches(ws_char).len()];
            if ws.contains('\t') {
                return Ok(None);
            }
            indents.push(ws.chars().count());
        }
        let Some(min) = content
            .iter()
            .zip(&indents)
            .filter(|(l, _)| !blank_line(l))
            .map(|(_, &i)| i)
            .min()
        else {
            return Ok(None);
        };
        let mut p = self.vec();
        for (l, &ind) in content.iter().zip(&indents) {
            p.push(hard());
            if blank_line(l) {
                if (margin && !l.is_empty()) || ind > min {
                    return Ok(None);
                }
                continue;
            }
            if matches!(l.last(), Some(Part::Text(s)) if s.ends_with(' ')) {
                return Ok(None);
            }
            let Part::Text(lead) = l[0] else {
                return Ok(None);
            };
            let trimmed = lead.trim_start_matches(ws_char);
            if margin && !trimmed.starts_with('|') {
                return Ok(None);
            }
            p.push(d.text(if margin { trimmed } else { drop_ws(lead, min) }));
            for part in &l[1..] {
                let x = match *part {
                    Part::Text(s) => d.text(s),
                    Part::Entry(e) if self.kind(e) == K::LONG_STRING_TEMPLATE_ENTRY => {
                        self.template_entry(e)?
                    }
                    Part::Entry(e) => self.txt(e),
                };
                p.push(x)
            }
        }
        let body = d.slice(p.into_bump_slice());
        Ok(Some(d.at_line(d.cat(&[
            d.text("\"\"\""),
            d.indent(self.cfg.indent, &[body]),
            hard(),
            d.text("\"\"\""),
        ]))))
    }
    fn plain(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let part = |b: &Self, n: N| {
            let s = b.syntax.text(n);
            if has_nl(s) {
                b.docs.verb(s)
            } else {
                b.docs.text(s)
            }
        };
        if !self
            .syntax
            .all(n)
            .any(|c| self.kind(c) == K::LONG_STRING_TEMPLATE_ENTRY)
        {
            return Ok(part(self, n));
        }
        let mut p = self.vec();
        for c in self.syntax.kids(n) {
            let x = if self.kind(c) == K::LONG_STRING_TEMPLATE_ENTRY {
                self.template_entry(c)?
            } else {
                part(self, c)
            };
            p.push(x)
        }
        Ok(self.docs.slice(p.into_bump_slice()))
    }
    fn template_entry(&mut self, e: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let x = self.expr(e).ok_or(Unsupported)?;
        ensure(!self.any_comment(e))?;
        let outer = std::mem::replace(&mut self.in_template, true);
        let doc = self.element(x);
        let doc = d.flat(doc);
        self.in_template = outer;
        let open = self.first(e).map_or(empty(), |f| self.txt(f));
        if doc.width != HAS_LINE_BREAK {
            return Ok(d.cat(&[open, doc, d.text("}")]));
        }
        let inner = self.element(x);
        Ok(d.at_line(d.cat(&[
            open,
            d.indent(self.cfg.indent, &[hard(), inner]),
            hard(),
            d.text("}"),
        ])))
    }
}
