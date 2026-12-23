use super::query::before_lambda;
use super::{Config, Edits, edit};
use crate::{text::unquote, tree::*};

pub(super) fn expression_body(t: Syntax, _: &Config, out: &mut Edits) {
    for d in t.scan([K::FUN, K::PROPERTY_ACCESSOR]) {
        let typed = if t.kind(d) == K::FUN {
            t.type_after_colon(d).is_some()
        } else {
            t.has(d, K::GET_KEYWORD)
                && (t.has(d, K::TYPE_REFERENCE)
                    || t.parent(d).is_some_and(|p| {
                        t.kind(p) == K::PROPERTY && t.type_after_colon(p).is_some()
                    }))
        };
        if !typed {
            continue;
        }
        let Some(b) = t.body_block(d).filter(|&b| !before_lambda(t, b)) else {
            continue;
        };
        let Some(r) = t.single(b).filter(|&r| t.kind(r) == K::RETURN) else {
            continue;
        };
        if t.has(r, K::LABEL_QUALIFIER) {
            continue;
        }
        let Some(x) = t.expr(r) else { continue };
        if t.comments_in(b).any(|c| !t.all(x).contains(&c)) {
            continue;
        }
        out.push(edit(t.start(b), t.start(x), "= "));
        out.push(edit(t.end(x), t.end(b), ""));
    }
}
pub(super) fn redundant_unit(t: Syntax, _: &Config, out: &mut Edits) {
    for f in t.scan([K::FUN]) {
        let (Some(ty), Some(ps), Some(b)) =
            (t.type_after_colon(f), t.param_list(f), t.body_block(f))
        else {
            continue;
        };
        if t.text(ty) != "Unit"
            || std::iter::successors(t.next(ps), |&x| t.next(x))
                .take_while(|&x| x <= ty)
                .any(|x| t.any_comment(x))
        {
            continue;
        }
        let mut labels: Vec<&str> = std::iter::successors(
            t.parent(f).filter(|&p| t.kind(p) == K::LABELED_EXPRESSION),
            |&p| t.parent(p).filter(|&q| t.kind(q) == K::LABELED_EXPRESSION),
        )
        .filter_map(|p| label_name(t, p))
        .collect();
        labels.extend(t.name(f));
        if t.tree
            .find_kinds(b, [K::RETURN], [])
            .any(|r| t.expr(r).is_some() && label_name(t, r).is_none_or(|l| labels.contains(&l)))
        {
            continue;
        }
        out.push(edit(t.end(ps), t.end(ty), ""));
    }
    if !out.is_empty() && t.shadows("Unit", "kotlin.Unit") {
        out.clear()
    }
}
fn label_name<'a>(t: Syntax<'a>, n: N) -> Option<&'a str> {
    let l = t.child(t.child(n, is_container)?, is_simple_name)?;
    Some(unquote(t.text(t.find(l, K::IDENTIFIER).unwrap_or(l))))
}
pub(super) fn redundant_return(t: Syntax, _: &Config, out: &mut Edits) {
    for d in t.scan([K::FUN, K::SECONDARY_CONSTRUCTOR, K::PROPERTY_ACCESSOR]) {
        let Some(b) = t.body_block(d) else { continue };
        let Some(r) = t
            .statements(b)
            .next_back()
            .filter(|&r| t.kind(r) == K::RETURN)
        else {
            continue;
        };
        if t.expr(r).is_some() || t.child(r, is_container).is_some() || t.any_comment(r) {
            continue;
        }
        let sep = |x: &N| is_ws(t.kind(*x)) || t.kind(*x) == K::SEMICOLON;
        let prev = std::iter::successors(t.prev(r), |&x| t.prev(x)).find(|x| !sep(x));
        let next = std::iter::successors(t.next(r), |&x| t.next(x)).find(|x| !sep(x));
        if [prev, next].into_iter().flatten().any(|x| t.is_cmt(x)) {
            continue;
        }
        let term = std::iter::successors(t.next(r), |&x| t.next(x))
            .find(|&x| !is_ws(t.kind(x)))
            .filter(|&x| t.kind(x) == K::SEMICOLON);
        out.push(edit(t.start(r), t.end(term.unwrap_or(r)), ""));
    }
}
