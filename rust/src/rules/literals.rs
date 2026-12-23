use super::query::word_sep;
use super::{Config, Edits, edit};
use crate::tree::*;

pub(super) fn template_braces(t: Syntax, _: &Config, out: &mut Edits) {
    for x in t.scan([K::LONG_STRING_TEMPLATE_ENTRY]) {
        let Some(y) = t.expr(x) else { continue };
        let simple = (t.kind(y) == K::REFERENCE_EXPRESSION && !t.text(y).contains('`'))
            || (t.kind(y) == K::THIS_EXPRESSION && t.text(y) == "this");
        if !simple || !word_sep(t.char_at(t.end(x))).is_empty() || t.any_comment(x) {
            continue;
        }
        let open = t.first(x).map_or("", |f| t.text(f));
        out.push(edit(
            t.start(x),
            t.end(x),
            format!("{}{}", &open[..open.len().saturating_sub(1)], t.text(y)),
        ));
    }
}
pub(super) fn number_case(t: Syntax, _: &Config, out: &mut Edits) {
    for n in t
        .tree
        .find_kinds(0, [], [K::INTEGER_LITERAL, K::FLOAT_LITERAL])
    {
        let s = t.text(n);
        if !s
            .bytes()
            .any(|b| matches!(b, b'X' | b'B' | b'U' | b'E' | b'F'))
        {
            continue;
        }
        let r = if t.kind(n) == K::FLOAT_LITERAL {
            s.replace('E', "e").replace('F', "f")
        } else {
            let hex = matches!(s.get(..2), Some("0x" | "0X"));
            let bin = !hex && matches!(s.get(..2), Some("0b" | "0B"));
            let (p, rest) = if hex || bin { s.split_at(2) } else { ("", s) };
            let d = rest.strip_suffix('L').unwrap_or(rest);
            let d = d.strip_suffix(['u', 'U']).unwrap_or(d);
            let suffix = &rest[d.len()..];
            let b = d.as_bytes();
            let ok = !b.is_empty()
                && b[0] != b'_'
                && b[b.len() - 1] != b'_'
                && b.iter().all(|&c| {
                    c == b'_'
                        || if hex {
                            c.is_ascii_hexdigit()
                        } else if bin {
                            c == b'0' || c == b'1'
                        } else {
                            c.is_ascii_digit()
                        }
                });
            if !ok {
                continue;
            }
            format!("{}{d}{}", p.to_lowercase(), suffix.replace('U', "u"))
        };
        if r != s {
            out.push(edit(t.start(n), t.end(n), r))
        }
    }
}
