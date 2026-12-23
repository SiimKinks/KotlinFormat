use super::{Config, Edit, Edits, edit};
use crate::config::Inference;
use crate::{
    text::{collapse, unquote, ws_char},
    tree::*,
};
use std::collections::HashSet;

const FACTORIES: [(&str, &str); 18] = [
    ("emptyList", "List"),
    ("listOf", "List"),
    ("mutableListOf", "MutableList"),
    ("arrayListOf", "ArrayList"),
    ("emptySet", "Set"),
    ("setOf", "Set"),
    ("mutableSetOf", "MutableSet"),
    ("hashSetOf", "HashSet"),
    ("linkedSetOf", "LinkedHashSet"),
    ("emptyMap", "Map"),
    ("mapOf", "Map"),
    ("mutableMapOf", "MutableMap"),
    ("hashMapOf", "HashMap"),
    ("linkedMapOf", "LinkedHashMap"),
    ("emptySequence", "Sequence"),
    ("sequenceOf", "Sequence"),
    ("emptyArray", "Array"),
    ("arrayOf", "Array"),
];
fn factory(name: &str) -> Option<&'static str> {
    FACTORIES.iter().find(|f| f.0 == name).map(|f| f.1)
}
fn number_type(t: Syntax, c: N) -> Option<&'static str> {
    let s = t.text(c).replace('_', "");
    match t.kind(c) {
        K::FLOAT_CONSTANT => Some(if s.ends_with(['f', 'F']) {
            "Float"
        } else {
            "Double"
        }),
        K::INTEGER_CONSTANT => {
            let (radix, rest) = match s.get(..2) {
                Some("0x" | "0X") => (16, &s[2..]),
                Some("0b" | "0B") => (2, &s[2..]),
                _ => (10, &s[..]),
            };
            let (digits, long) = match rest.strip_suffix('L') {
                Some(d) => (d, true),
                None => (rest, false),
            };
            if digits.is_empty() || digits.len() > 38 {
                return None;
            }
            let v = u128::from_str_radix(digits, radix).ok()?;
            if long {
                (v <= i64::MAX as u128).then_some("Long")
            } else {
                (v <= i32::MAX as u128).then_some("Int")
            }
        }
        _ => None,
    }
}
fn literal_type(t: Syntax, x: N) -> Option<&'static str> {
    match t.kind(x) {
        K::STRING_TEMPLATE => Some("String"),
        K::PREFIX_EXPRESSION => t
            .unary_base(x)
            .filter(|&b| t.op_token(x) == K::MINUS && is_constant(t.kind(b)))
            .and_then(|b| number_type(t, b)),
        K::BOOLEAN_CONSTANT => Some("Boolean"),
        K::CHARACTER_CONSTANT => Some("Char"),
        k if is_constant(k) => number_type(t, x),
        _ => None,
    }
}
pub(super) fn redundant_type(t: Syntax, cfg: &Config, out: &mut Edits) {
    let mut shadowed: Option<Option<HashSet<&str>>> = None;
    for d in t.scan([K::FUN, K::PROPERTY]) {
        let Some(ty) = t.type_after_colon(d) else {
            continue;
        };
        let fun = t.kind(d) == K::FUN;
        let x = if fun {
            if t.has(d, K::EQ) { t.expr(d) } else { None }
        } else if t.has(d, K::PROPERTY_DELEGATE)
            || t.has(d, K::BACKING_FIELD)
            || t.getter(d).is_some_and(|g| t.has(g, K::TYPE_REFERENCE))
        {
            None
        } else if let Some(i) = t.after_eq(d) {
            Some(i)
        } else if t.has(d, K::VAR_KEYWORD) {
            None
        } else {
            t.getter(d)
                .filter(|&g| t.has(g, K::EQ))
                .and_then(|g| t.expr(g))
        };
        let Some(x) = x else { continue };
        let p = t.parent(d).unwrap();
        let local = if fun {
            p != 0 && t.kind(p) != K::CLASS_BODY && t.parent_kind(p) != Some(K::SCRIPT)
        } else {
            t.property_local(d)
        };
        if cfg.explicit_api
            && !local
            && !t.has_modifier(d, K::PRIVATE_KEYWORD)
            && !t.has_modifier(d, K::INTERNAL_KEYWORD)
        {
            continue;
        }
        let colon = t.find(d, K::COLON).unwrap();
        if (colon..t.tree.subtree_end(ty)).any(|n| t.is_cmt(n)) {
            continue;
        }
        let remove = edit(t.start(colon), t.end(ty), "");
        let declared = collapse(t.text(ty));
        if Some(declared.as_str()) == literal_type(t, x) {
            out.push(remove);
            continue;
        }
        if cfg.inference == Inference::Literals {
            continue;
        }
        let trust = cfg.inference == Inference::Expressions && !t.has(d, K::VAR_KEYWORD);
        let before = out.len();
        named_call(t, ty, x, &mut shadowed, remove.clone(), out, trust);
        if out.len() == before
            && trust
            && !t.has(ty, K::NULLABLE_TYPE)
            && self_typed(t, x)
            && !t
                .all(x)
                .any(|n| t.kind(n) == K::REFERENCE_EXPRESSION && Some(t.ref_name(n)) == t.name(d))
        {
            out.push(remove)
        }
    }
}
fn self_typed(t: Syntax, x: N) -> bool {
    let last = if t.kind(x) == K::DOT_QUALIFIED_EXPRESSION {
        t.selector(x).unwrap_or(x)
    } else {
        x
    };
    match t.kind(last) {
        K::CALL_EXPRESSION => {
            t.values(last).next().is_some()
                || t.lambda_args(last).next().is_some()
                || t.has(last, K::TYPE_ARGUMENT_LIST)
        }
        K::REFERENCE_EXPRESSION | K::THIS_EXPRESSION | K::ARRAY_ACCESS_EXPRESSION => true,
        _ => false,
    }
}
fn named_call<'a>(
    t: Syntax<'a>,
    ty: N,
    x: N,
    shadowed: &mut Option<Option<HashSet<&'a str>>>,
    remove: Edit,
    out: &mut Edits,
    trust: bool,
) {
    let Some(ut) = t
        .child(ty, is_type_element)
        .filter(|&u| t.kind(u) == K::USER_TYPE)
    else {
        return;
    };
    let dotted = t.kind(x) == K::DOT_QUALIFIED_EXPRESSION;
    let Some(call) =
        (if dotted { t.selector(x) } else { Some(x) }).filter(|&c| t.kind(c) == K::CALL_EXPRESSION)
    else {
        return;
    };
    let Some(callee) = t
        .callee(call)
        .filter(|&c| t.kind(c) == K::REFERENCE_EXPRESSION)
    else {
        return;
    };
    let name = t.ref_name(callee);
    match shadowed.get_or_insert_with(|| shadowed_names(t)) {
        None => return,
        Some(s) => {
            if s.contains(name) {
                return;
            }
        }
    }
    let called = if dotted {
        collapse(&format!("{}.{name}", t.text(t.receiver(x))))
    } else {
        collapse(name)
    };
    let path = collapse(t.text(ut).split('<').next().unwrap());
    let is_factory = !dotted && factory(name) == Some(path.as_str());
    if called != path && !is_factory {
        return;
    }
    let args = |n: N| {
        t.find(n, K::TYPE_ARGUMENT_LIST)
            .map(|l| collapse(t.text(l)))
    };
    let (da, ca) = (args(ut), args(call));
    if ca == da || (is_factory && ca.is_none() && arguments_infer(t, call, ut, trust)) {
        out.push(remove);
        return;
    }
    if ca.is_none()
        && let Some(da) = da
    {
        out.push(remove);
        out.push(edit(t.end(callee), t.end(callee), da))
    }
}
fn arguments_infer(t: Syntax, call: N, ut: N, trust: bool) -> bool {
    let types: Vec<String> = t.find(ut, K::TYPE_ARGUMENT_LIST).map_or(vec![], |l| {
        t.of(l, K::TYPE_PROJECTION)
            .map(|p| collapse(t.text(p)))
            .collect()
    });
    if t.values(call).next().is_none()
        || t.lambda_args(call).next().is_some()
        || t.values(call).any(|a| t.has(a, K::MUL) || t.is_named(a))
    {
        return false;
    }
    let infers = |x: Option<N>, ty: &str| {
        x.is_some_and(|x| {
            literal_type(t, x) == Some(ty) || trust && !ty.ends_with('?') && self_typed(t, x)
        })
    };
    t.values(call).all(|a| {
        let x = t.expr(a);
        match types.len() {
            1 => infers(x, &types[0]),
            2 => x.is_some_and(|x| {
                t.kind(x) == K::BINARY_EXPRESSION
                    && unquote(t.text(t.op_ref(x))) == "to"
                    && infers(t.left(x), &types[0])
                    && infers(t.right(x), &types[1])
            }),
            _ => false,
        }
    })
}
fn shadowed_names<'a>(t: Syntax<'a>) -> Option<HashSet<&'a str>> {
    let imports: Vec<N> = t
        .import_list()
        .map_or(vec![], |l| t.of(l, K::IMPORT_DIRECTIVE).collect());
    if imports.iter().any(|&i| t.has(i, K::MUL)) {
        return None;
    }
    let mut s = HashSet::new();
    for f in t.scan([K::FUN]) {
        s.extend(t.name(f));
        if t.name(f) == Some("invoke") && t.has_modifier(f, K::OPERATOR_KEYWORD) {
            s.extend(
                t.ancestors(f)
                    .find(|&a| is_class(t.kind(a)))
                    .and_then(|c| t.name(c)),
            )
        }
    }
    for i in imports {
        if let Some(n) = t.imported_name(i)
            && factory(n).is_some()
            && t.expr(i).and_then(|r| t.qualified_name(r))
                != Some(format!("kotlin.collections.{n}"))
        {
            s.insert(n);
        }
    }
    Some(s)
}
pub(super) fn any_bound(t: Syntax, _: &Config, out: &mut Edits) {
    for l in t.scan([K::TYPE_PARAMETER_LIST]) {
        let owner = t.parent(l).unwrap();
        let list = t.find(owner, K::TYPE_CONSTRAINT_LIST);
        let cons: Vec<N> = list.map_or(vec![], |c| t.of(c, K::TYPE_CONSTRAINT).collect());
        let subject = |c: N| t.child(c, is_simple_name).map(|s| t.ref_name(s));
        let nullable_any = |r: N| {
            let s: String = t
                .text(r)
                .chars()
                .filter(|&c| !ws_char(c) && c != '(' && c != ')')
                .collect();
            match s.as_str() {
                "Any?" => !t.shadows("Any", "kotlin.Any"),
                "kotlin.Any?" => !t.shadows("kotlin", "kotlin"),
                _ => false,
            }
        };
        let redundant: Vec<N> = t
            .of(l, K::TYPE_PARAMETER)
            .filter(|&p| {
                let b: Vec<Option<N>> = t
                    .find(p, K::TYPE_REFERENCE)
                    .map(Some)
                    .into_iter()
                    .chain(
                        cons.iter()
                            .filter(|&&c| subject(c) == t.name(p))
                            .map(|&c| t.find(c, K::TYPE_REFERENCE)),
                    )
                    .collect();
                b.len() == 1 && b[0].is_some_and(nullable_any)
            })
            .collect();
        if redundant.is_empty() {
            continue;
        }
        let removal = |scope: N, s: usize, z: usize, rep: &str| {
            (!t.comments_in(t.parent(scope).unwrap())
                .any(|c| s.max(t.start(c)) < z.min(t.end(c))))
            .then(|| edit(s, z, rep))
        };
        for &p in &redundant {
            if let (Some(n), Some(b)) = (t.find(p, K::IDENTIFIER), t.find(p, K::TYPE_REFERENCE)) {
                out.extend(removal(p, t.end(n), t.end(b), ""))
            }
        }
        let Some(list) = list else { continue };
        let removed: Vec<N> = cons
            .iter()
            .copied()
            .filter(|&c| {
                t.first(c).is_some_and(|f| is_simple_name(t.kind(f)))
                    && redundant.iter().any(|&p| t.name(p) == subject(c))
            })
            .collect();
        if removed.is_empty() {
            continue;
        }
        let kept: Vec<N> = cons
            .iter()
            .copied()
            .filter(|c| !removed.contains(c))
            .collect();
        let edits: Vec<Option<Edit>> = match kept.last() {
            None => vec![(|| {
                let prev = t.code_before(t.find(owner, K::WHERE_KEYWORD)?)?;
                let next = t.code_after(list).filter(|&n| t.end(n) <= t.end(owner));
                if next.is_none() && is_class(t.kind(owner)) {
                    let n = std::iter::successors(t.next(owner), |&x| t.next(x))
                        .find(|&x| !t.trivia(x));
                    if match n.map(|n| t.kind(n)) {
                        None => t.code_after(owner).is_some(),
                        Some(
                            K::SECONDARY_CONSTRUCTOR | K::SCRIPT_INITIALIZER | K::COMPANION_BLOCK,
                        ) => true,
                        Some(k) if is_decl(k) => false,
                        Some(k) => k != K::RBRACE,
                    } {
                        return None;
                    }
                }
                removal(
                    owner,
                    t.end(prev),
                    next.map_or(t.end(list), |n| t.start(n)),
                    if next.is_some() { " " } else { "" },
                )
            })()],
            Some(&lk) => {
                let mut v: Vec<_> = removed
                    .iter()
                    .filter(|&&r| r < lk)
                    .map(|&r| {
                        let n = cons[cons.iter().position(|&c| c == r).unwrap() + 1];
                        removal(list, t.start(r), t.start(n), "")
                    })
                    .collect();
                if removed.last() == cons.last() {
                    v.push(removal(list, t.end(lk), t.end(list), ""))
                }
                v
            }
        };
        if edits.iter().all(|x| x.is_some()) {
            out.extend(edits.into_iter().flatten())
        }
    }
}
