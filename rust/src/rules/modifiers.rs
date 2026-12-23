use super::accessors::{accessor_removable, bodyless};
use super::{Config, Edits, edit};
use crate::tree::*;

const ORDER: [&str; 28] = [
    "public",
    "protected",
    "private",
    "internal",
    "expect",
    "actual",
    "final",
    "open",
    "abstract",
    "sealed",
    "const",
    "external",
    "override",
    "lateinit",
    "tailrec",
    "vararg",
    "suspend",
    "inner",
    "enum",
    "annotation",
    "fun",
    "companion",
    "inline",
    "value",
    "infix",
    "operator",
    "data",
    "error",
];
pub(super) fn modifier_order(t: Syntax, _: &Config, out: &mut Edits) {
    for l in t.scan([K::MODIFIER_LIST]) {
        let kw: Vec<(N, Option<usize>)> = t
            .kids(l)
            .filter(|&c| is_modifier(t.kind(c)) && t.kind(c) != K::FUN_KEYWORD)
            .map(|c| (c, ORDER.iter().position(|o| *o == t.text(c))))
            .collect();
        if kw.len() < 2
            || kw.iter().any(|k| k.1.is_none())
            || kw.windows(2).all(|w| w[0].1 <= w[1].1)
            || t.any_comment(l)
        {
            continue;
        }
        let mut s = kw.clone();
        s.sort_by_key(|x| x.1);
        for (a, b) in kw.iter().zip(&s) {
            if t.text(a.0) != t.text(b.0) {
                out.push(edit(t.start(a.0), t.end(a.0), t.text(b.0)))
            }
        }
    }
}
pub(super) fn redundant_public(t: Syntax, cfg: &Config, out: &mut Edits) {
    use K::*;
    if cfg.explicit_api {
        return;
    }
    let nonpublic = |x| {
        [PRIVATE_KEYWORD, PROTECTED_KEYWORD, INTERNAL_KEYWORD]
            .into_iter()
            .any(|k| t.has_modifier(x, k))
    };
    let member = |x| {
        t.parent(x)
            .is_some_and(|p| p == 0 || t.kind(p) == CLASS_BODY || t.parent_kind(p) == Some(SCRIPT))
    };
    for m in t.scan([MODIFIER_LIST]) {
        let Some(keyword) = t.find(m, PUBLIC_KEYWORD) else {
            continue;
        };
        let owner = t.parent(m).unwrap();
        if nonpublic(owner) || t.has(m, OVERRIDE_KEYWORD) || t.of(m, PUBLIC_KEYWORD).count() != 1 {
            continue;
        }
        let kind = t.kind(owner);
        let allowed = match kind {
            CLASS | OBJECT_DECLARATION | FUN | PROPERTY | TYPEALIAS => member(owner),
            PRIMARY_CONSTRUCTOR | SECONDARY_CONSTRUCTOR => t
                .ancestors(owner)
                .find(|&n| is_class_or_object(t.kind(n)))
                .is_some_and(|n| {
                    t.kind(n) == CLASS
                        && !t.has_modifier(n, ENUM_KEYWORD)
                        && !t.has_modifier(n, SEALED_KEYWORD)
                }),
            VALUE_PARAMETER => {
                t.parent(owner)
                    .is_some_and(|p| t.parent_kind(p) == Some(PRIMARY_CONSTRUCTOR))
                    && (t.has(owner, VAL_KEYWORD) || t.has(owner, VAR_KEYWORD))
            }
            PROPERTY_ACCESSOR => {
                let p = t.parent(owner).unwrap();
                member(p)
                    && !nonpublic(p)
                    && (!t.has_modifier(p, OVERRIDE_KEYWORD) || t.has_modifier(p, PUBLIC_KEYWORD))
            }
            _ => false,
        };
        if !allowed {
            continue;
        }
        let Some(next) = t
            .leaves_after(keyword)
            .find(|&x| !is_ws(t.kind(x)) && !t.empty(x))
        else {
            continue;
        };
        if kind == PROPERTY_ACCESSOR
            && bodyless(t, owner)
            && t.sig(m).count() == 1
            && !t.is_cmt(next)
        {
            let p = t.parent(owner).unwrap();
            if !accessor_removable(t, p, owner, &t.accessors(p), true) {
                continue;
            }
            let start = t
                .leaves_before(owner)
                .find(|&x| !is_ws(t.kind(x)))
                .map_or(t.start(owner), |x| t.end(x));
            out.push(edit(start, t.end(owner), ""));
            continue;
        }
        if !t.is_cmt(next) {
            out.push(edit(t.start(keyword), t.start(next), ""));
            continue;
        }
        let prev = t
            .leaves_before(keyword)
            .find(|&x| !is_ws(t.kind(x)) && !t.empty(x));
        let start = prev.map_or(0, |x| t.end(x));
        let sep = match prev {
            None => "",
            Some(n) if t.is_cmt(n) => &t.src[start..t.start(keyword)],
            _ if kind == PRIMARY_CONSTRUCTOR && t.kind(next) == EOL_COMMENT => continue,
            _ if kind == VALUE_PARAMETER && t.kind(next) == EOL_COMMENT => "\n",
            _ if matches!(kind, PRIMARY_CONSTRUCTOR | VALUE_PARAMETER) => " ",
            _ if t.src[start..t.start(keyword)].matches('\n').count() > 1 => "\n\n",
            _ => "\n",
        };
        out.push(edit(start, t.start(next), sep))
    }
}
