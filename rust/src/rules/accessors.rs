use super::query::overlaps;
use super::{Config, Edits, edit};
use crate::{text::collapse, tree::*};

fn same_type(t: Syntax, a: Option<N>, b: Option<N>) -> bool {
    matches!((a, b), (Some(a), Some(b)) if collapse(t.text(a)) == collapse(t.text(b)))
}
fn setter_parameter(t: Syntax, a: N) -> Option<N> {
    t.find(t.param_list(a)?, K::VALUE_PARAMETER)
}
fn redundant_parameter_type(t: Syntax, a: N) -> bool {
    let Some(ty) = setter_parameter(t, a).and_then(|p| t.find(p, K::TYPE_REFERENCE)) else {
        return true;
    };
    let p = t.parent(a).unwrap();
    let pt = t
        .type_after_colon(p)
        .or_else(|| t.getter(p).and_then(|g| t.find(g, K::TYPE_REFERENCE)));
    let ann = |x: N| {
        t.tree
            .find_kinds(x, [K::ANNOTATION_ENTRY, K::FUNCTION_TYPE], [])
            .next()
            .is_some()
    };
    same_type(t, Some(ty), pt) || (!ann(ty) && !pt.is_some_and(ann))
}
pub(super) fn accessor_type(t: Syntax, _: &Config, out: &mut Edits) {
    for a in t.scan([K::PROPERTY_ACCESSOR]) {
        let setter = t.has(a, K::SET_KEYWORD);
        let p = t.parent(a).unwrap();
        let (before, ty) = if setter {
            let Some(x) = setter_parameter(t, a) else {
                continue;
            };
            (t.find(x, K::IDENTIFIER), t.find(x, K::TYPE_REFERENCE))
        } else {
            (
                t.param_list(a).and_then(|l| t.find(l, K::RPAR)),
                t.find(a, K::TYPE_REFERENCE),
            )
        };
        let (Some(b), Some(ty)) = (before, ty) else {
            continue;
        };
        let (s, z) = (t.end(b), t.end(ty));
        if t.comments_in(a)
            .any(|c| overlaps(s, z, t.start(c), t.end(c)))
        {
            continue;
        }
        let ok = if setter {
            setter_parameter(t, a).and_then(|x| t.after_eq(x)).is_none()
                && redundant_parameter_type(t, a)
        } else {
            same_type(t, Some(ty), t.type_after_colon(p)) && t.expr(a).is_some()
        };
        if ok {
            out.push(edit(s, z, ""))
        }
    }
}
pub(super) fn bodyless(t: Syntax, a: N) -> bool {
    t.expr(a).is_none() && t.param_list(a).is_none() && !t.has(a, K::TYPE_REFERENCE)
}
fn is_field(t: Syntax, n: Option<N>) -> bool {
    n.is_some_and(|n| t.kind(n) == K::REFERENCE_EXPRESSION && t.text(n) == "field")
}
fn restates_default(t: Syntax, a: N) -> bool {
    let b = t.expr(a);
    if t.has(a, K::GET_KEYWORD) {
        return is_field(
            t,
            match b {
                Some(b) if t.kind(b) == K::BLOCK => t
                    .single(b)
                    .filter(|&r| t.kind(r) == K::RETURN && !t.has(r, K::LABEL_QUALIFIER))
                    .and_then(|r| t.expr(r)),
                b => b,
            },
        );
    }
    let Some(s) = b
        .filter(|&b| t.kind(b) == K::BLOCK)
        .and_then(|b| t.single(b))
        .filter(|&s| t.bin_op(s) == Some(K::EQ))
    else {
        return false;
    };
    let name = setter_parameter(t, a).and_then(|p| t.name(p));
    is_field(t, t.left(s))
        && name.is_some_and(|n| {
            n != "field"
                && t.right(s)
                    .is_some_and(|r| t.kind(r) == K::REFERENCE_EXPRESSION && t.ref_name(r) == n)
        })
}
pub(super) fn redundant_accessor(t: Syntax, _: &Config, out: &mut Edits) {
    for p in t.scan([K::PROPERTY]) {
        if !t.has(p, K::PROPERTY_ACCESSOR) {
            continue;
        }
        let acc = t.accessors(p);
        let keeps = |a: N| t.modifiers(a).is_some();
        let applied: Vec<N> = acc
            .iter()
            .copied()
            .filter(|&a| {
                (restates_default(t, a) || (bodyless(t, a) && !keeps(a)))
                    && accessor_removable(t, p, a, &acc, !keeps(a))
            })
            .collect();
        let placeholder = |a: N| {
            t.find(a, K::GET_KEYWORD)
                .or_else(|| t.find(a, K::SET_KEYWORD))
                .unwrap()
        };
        for &a in &applied {
            let next = acc.iter().copied().skip_while(|&x| x != a).nth(1);
            let live = next.filter(|n| !(applied.contains(n) && !keeps(*n)));
            out.push(if keeps(a) {
                match live {
                    Some(n) => edit(t.end(placeholder(a)), t.start(n), "\n"),
                    None => edit(t.end(placeholder(a)), t.end(t.expr(a).unwrap_or(a)), ""),
                }
            } else if let Some(n) = live {
                edit(t.start(a), t.start(n), "")
            } else {
                let code = |&x: &N| t.is_code(x) && t.kind(x) != K::SEMICOLON;
                let last = t
                    .all(a)
                    .rev()
                    .find(|x| t.tree.is_token(*x) && code(x))
                    .unwrap();
                edit(
                    t.end(t.leaves_before(a).find(code).unwrap()),
                    t.end(last),
                    "",
                )
            });
        }
    }
}
pub(super) fn accessor_removable(t: Syntax, p: N, a: N, acc: &[N], whole: bool) -> bool {
    let setter = t.has(a, K::SET_KEYWORD);
    let var = t.has(p, K::VAR_KEYWORD);
    let pp = t.parent(p).unwrap();
    let ann = |m: N, f: &dyn Fn(N) -> bool| {
        t.kids(m).any(|c| match t.kind(c) {
            K::ANNOTATION_ENTRY => f(c),
            K::ANNOTATION => t.of(c, K::ANNOTATION_ENTRY).any(f),
            _ => false,
        })
    };
    let short = |x: N| {
        t.find(x, K::CONSTRUCTOR_CALLEE)
            .and_then(|c| t.find(c, K::TYPE_REFERENCE))
            .and_then(|r| t.find(r, K::USER_TYPE))
            .and_then(|u| t.find(u, K::REFERENCE_EXPRESSION))
            .map(|r| t.ref_name(r))
    };
    if (t.property_local(p) && t.parent_kind(pp) != Some(K::SCRIPT))
        || t.has(p, K::BACKING_FIELD)
        || t.has_modifier(p, K::CONST_KEYWORD)
        || t.modifiers(p)
            .is_some_and(|m| ann(m, &|x| short(x) == Some("JvmField")))
        || (setter && !var)
    {
        return false;
    }
    if !bodyless(t, a) {
        let owner = if t.kind(pp) == K::CLASS_BODY {
            t.parent(pp).filter(|&o| is_class(t.kind(o)))
        } else {
            None
        };
        let m = |n: N, k: K| t.has_modifier(n, k);
        let receiver = t
            .kids(p)
            .take_while(|&c| t.kind(c) != K::COLON)
            .any(|c| t.kind(c) == K::TYPE_REFERENCE);
        if t.has(p, K::PROPERTY_DELEGATE)
            || receiver
            || [
                K::LATEINIT_KEYWORD,
                K::ABSTRACT_KEYWORD,
                K::EXPECT_KEYWORD,
                K::EXTERNAL_KEYWORD,
                K::INLINE_KEYWORD,
            ]
            .iter()
            .any(|&k| m(p, k))
            || owner.is_some_and(|o| {
                t.has(o, K::INTERFACE_KEYWORD)
                    || m(o, K::EXPECT_KEYWORD)
                    || m(o, K::EXTERNAL_KEYWORD)
            })
            || m(a, K::INLINE_KEYWORD)
            || m(a, K::EXTERNAL_KEYWORD)
        {
            return false;
        }
        if setter {
            if setter_parameter(t, a).is_some_and(|x| t.modifiers(x).is_some())
                || t.after_eq(p).is_none()
                || !redundant_parameter_type(t, a)
            {
                return false;
            }
        } else {
            let open = (m(p, K::OPEN_KEYWORD)
                || (m(p, K::OVERRIDE_KEYWORD) && !m(p, K::FINAL_KEYWORD)))
                && owner.is_some_and(|o| {
                    !t.has(o, K::INTERFACE_KEYWORD)
                        && !m(o, K::ENUM_KEYWORD)
                        && (m(o, K::OPEN_KEYWORD)
                            || m(o, K::ABSTRACT_KEYWORD)
                            || m(o, K::SEALED_KEYWORD))
                });
            let ty = t.find(a, K::TYPE_REFERENCE);
            if (!var && !open) || (ty.is_some() && !same_type(t, ty, t.type_after_colon(p))) {
                return false;
            }
        }
    }
    let next = acc.iter().copied().skip_while(|&x| x != a).nth(1);
    let code = |&x: &N| t.is_code(x) && t.kind(x) != K::SEMICOLON;
    let before = if whole {
        t.leaves_before(a).find(code).unwrap()
    } else {
        t.find(a, K::GET_KEYWORD)
            .or_else(|| t.find(a, K::SET_KEYWORD))
            .unwrap()
    };
    let (s, z) = (t.end(before), next.map_or(t.end(a), |n| t.start(n)));
    if t.comments_in(p)
        .any(|c| overlaps(s, z, t.start(c), t.end(c)))
    {
        return false;
    }
    let mut following = t
        .leaves_after(p)
        .filter(|&x| t.is_code(x))
        .skip_while(|&x| t.kind(x) == K::SEMICOLON)
        .peekable();
    let Some(&n) = following.peek() else {
        return true;
    };
    let after = following.find(|&x| {
        !std::iter::successors(Some(x), |&y| t.parent(y))
            .any(|y| matches!(t.kind(y), K::MODIFIER_LIST | K::ANNOTATION_ENTRY))
    });
    !matches!(
        t.kind(n),
        K::LPAR | K::LBRACE | K::LBRACKET | K::PLUSPLUS | K::MINUSMINUS
    ) && !after.is_some_and(|x| matches!(t.text(x), "get" | "set"))
}
