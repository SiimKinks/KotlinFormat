use super::query::{before_companion_block, before_lambda, modifier_text};
use super::{Config, Edits, edit};
use crate::tree::*;

pub(super) fn empty_class_body(t: Syntax, _: &Config, out: &mut Edits) {
    for b in t.scan([K::CLASS_BODY]) {
        if t.parent(b).is_some_and(|o| {
            t.kind(o) == K::COMPANION_BLOCK
                || t.kind(o) == K::OBJECT_DECLARATION && t.parent_kind(o) == Some(K::OBJECT_LITERAL)
        }) || before_lambda(t, b)
            || before_companion_block(t, b)
            || !t
                .kids(b)
                .all(|c| matches!(t.kind(c), K::WHITE_SPACE | K::LBRACE | K::RBRACE))
        {
            continue;
        }
        let space = t.prev(b).filter(|&p| {
            is_ws(t.kind(p)) && !t.prev_leaf(p).is_some_and(|c| t.kind(c) == K::EOL_COMMENT)
        });
        out.push(edit(t.start(space.unwrap_or(b)), t.end(b), ""));
    }
}
fn constructor_start(t: Syntax, c: N) -> Option<usize> {
    let p = t.prev_leaf(c);
    if t.leaves_before(c)
        .find(|&x| !is_ws(t.kind(x)))
        .is_some_and(|x| t.is_cmt(x))
    {
        return None;
    }
    Some(match p {
        Some(p) if is_ws(t.kind(p)) => t.start(p),
        _ => t.start(c),
    })
}
pub(super) fn constructor_keyword(t: Syntax, _: &Config, out: &mut Edits) {
    for c in t.scan([K::PRIMARY_CONSTRUCTOR]) {
        let Some(p) = t.param_list(c) else { continue };
        if !t.has(c, K::CONSTRUCTOR_KEYWORD)
            || t.modifiers(c).is_some()
            || t.comments_in(c).any(|x| x < p)
        {
            continue;
        }
        if let Some(s) = constructor_start(t, c) {
            out.push(edit(s, t.start(p), ""))
        }
    }
}
pub(super) fn empty_primary_constructor(t: Syntax, _: &Config, out: &mut Edits) {
    for c in t.scan([K::PRIMARY_CONSTRUCTOR]) {
        let k = t.parent(c).unwrap();
        if !is_class(t.kind(k)) {
            continue;
        }
        let Some(p) = t.param_list(c) else { continue };
        if t.has_params(p)
            || t.modifiers(c).is_some()
            || t.any_comment(c)
            || t.has(k, K::INTERFACE_KEYWORD)
            || t.secondary_constructors(k)
            || [K::DATA_KEYWORD, K::VALUE_KEYWORD, K::INLINE_KEYWORD]
                .iter()
                .any(|&m| t.has_modifier(k, m))
            || t.is_expect(k)
        {
            continue;
        }
        let ends_header = std::iter::successors(t.next(c), |&x| t.next(x)).all(|x| t.trivia(x));
        let next = std::iter::successors(t.next(k), |&x| t.next(x)).find(|&x| !t.trivia(x));
        let absorbs = ends_header
            && match next.map(|n| t.kind(n)) {
                Some(K::SECONDARY_CONSTRUCTOR | K::COMPANION_BLOCK) => true,
                Some(n) if is_decl(n) && n != K::SCRIPT_INITIALIZER => false,
                _ => t.leaves_after(k).find(|&x| !t.trivia(x)).is_some_and(|l| {
                    let s = t.text(l);
                    modifier_text(s) || s == "constructor" || s == "(" || s.starts_with('@')
                }),
            };
        if !absorbs && let Some(s) = constructor_start(t, c) {
            out.push(edit(s, t.end(c), ""))
        }
    }
}
