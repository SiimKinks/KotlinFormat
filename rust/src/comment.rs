use crate::{
    builder::*,
    doc::*,
    text::{has_nl, ws_char},
    tree::*,
};
fn indent_len(l: &str) -> usize {
    l.bytes().take_while(|&b| b == b' ' || b == b'\t').count()
}
impl<'a> Layout<'a> {
    pub fn normalized(&mut self, n: N) -> DocRef<'a> {
        if self.any_comment(n) {
            self.verbatim(n)
        } else {
            self.docs.owned(&self.compact_text(n))
        }
    }
    fn indent_of_line_at(&self, at: usize) -> usize {
        let s = self.src[..at].rfind('\n').map_or(0, |i| i + 1);
        indent_len(&self.src[s..])
    }
    fn range_from_line_break(&self, start: usize, end: usize) -> std::ops::Range<usize> {
        self.src[..start].rfind('\n').unwrap_or(0)..end
    }
    pub fn comment(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        if self.kind(n) == K::DOC_COMMENT {
            if self.starts_line(n) {
                if let Some(x) = self.kdoc(self.syntax.text(n)) {
                    return x;
                }
            } else {
                self.kdoc_after_code = true
            }
        }
        let text = self.syntax.text(n).trim_end_matches(ws_char);
        if !has_nl(text) {
            return d.text(text);
        }
        let mut lines = text.split('\n');
        let head = lines.next().unwrap();
        let starred = lines
            .clone()
            .filter(|l| !l.trim_matches(ws_char).is_empty())
            .all(|l| l.trim_start_matches(ws_char).starts_with('*'));
        let start = self.start(n);
        let line_indent = self.indent_of_line_at(start);
        if !starred {
            let range = self.range_from_line_break(start, start + text.len());
            self.anchored.push(range)
        }
        let mut p = self.vec();
        p.push(d.text(head.trim_end_matches(ws_char)));
        for l in lines {
            p.push(hard());
            if l.trim_matches(ws_char).is_empty() {
                continue;
            }
            if starred {
                p.push(space());
                p.push(d.text(l.trim_matches(ws_char)))
            } else {
                p.push(d.text(l[indent_len(l).min(line_indent)..].trim_end_matches(ws_char)))
            }
        }
        d.at_line(d.slice(p.into_bump_slice()))
    }
    pub fn verbatim(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let claimed = self.first(n).filter(|c| self.claimed.contains(c));
        let start = self.start(claimed.and_then(|c| self.next_sig(c)).unwrap_or(n));
        let text = self.syntax.src[start..self.end(n)].trim_end_matches(ws_char);
        let range = if has_nl(text) {
            self.range_from_line_break(start, start + text.len())
        } else {
            start..start + text.len()
        };
        self.fallbacks.push((range, self.kind(n)));
        if !has_nl(text) {
            return d.text(text);
        }
        let base = self.indent_of_line_at(start);
        let mut p = self.vec();
        let mut pos = 0;
        for s in self.syntax.all(n) {
            if self.kind(s) != K::STRING_TEMPLATE || !has_nl(self.text(s)) {
                continue;
            }
            let (a, b) = (self.start(s) - start, self.end(s) - start);
            if a < pos {
                continue;
            }
            self.reindented(&text[pos..a], base, &mut p);
            p.push(d.verb(&text[a..b]));
            pos = b;
        }
        self.reindented(&text[pos..], base, &mut p);
        d.at_line(d.slice(p.into_bump_slice()))
    }
    fn reindented(&self, code: &'a str, base: usize, p: &mut Parts<'a>) {
        let last = code.split('\n').count() - 1;
        for (i, l) in code.split('\n').enumerate() {
            let mut c = l;
            if i > 0 {
                p.push(hard());
                c = &l[indent_len(l).min(base)..]
            }
            if i < last {
                c = c.trim_end_matches(ws_char)
            }
            if !c.is_empty() {
                p.push(self.docs.text(c))
            }
        }
    }
}
