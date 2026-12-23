use super::query::{all_brackets, is_value_of, no_labels, soft_keyword, word_sep};
use super::{Config, Edits, edit};
use crate::{text::ws_char, tree::*};
use std::collections::HashSet;

pub(super) fn clarifying_parentheses(t: Syntax, _: &Config, out: &mut Edits) {
    for b in t.scan([K::BINARY_EXPRESSION]) {
        if t.op_token(b) != K::OROR {
            continue;
        }
        for o in [t.left(b), t.right(b)].into_iter().flatten() {
            if t.bin_op(o) == Some(K::ANDAND) {
                out.push(edit(t.start(o), t.start(o), "("));
                out.push(edit(t.end(o), t.end(o), ")"))
            }
        }
    }
}
pub(super) fn empty_call_parentheses(t: Syntax, _: &Config, out: &mut Edits) {
    for c in t.scan([K::CALL_EXPRESSION]) {
        let Some(l) = t.lambda_args(c).next() else {
            continue;
        };
        let Some(a) = t.arg_list(c) else { continue };
        if t.values(c).next().is_some()
            || !t
                .callee(c)
                .is_some_and(|x| t.kind(x) == K::REFERENCE_EXPRESSION && !soft_keyword(t.text(x)))
            || !t.is(t.expr(l), K::LAMBDA_EXPRESSION)
            || t.comments_in(c).any(|x| x >= a && x < l)
        {
            continue;
        }
        out.push(edit(t.start(a), t.start(l), " "));
    }
}
#[derive(PartialEq, Clone, Copy)]
enum Pos {
    Delimited,
    Value,
    WhenCondition,
    Statement,
}
fn left_edge(t: Syntax, n: N) -> Vec<N> {
    std::iter::successors(Some(n), |&x| t.kids(x).find(|&c| !t.trivia(c))).collect()
}
fn right_edge(t: Syntax, n: N) -> Vec<N> {
    std::iter::successors(Some(n), |&x| {
        if t.kind(x) == K::BLOCK && t.single_branch(x) {
            t.single(x)
        } else {
            t.kids(x)
                .filter(|&c| !t.trivia(c) && t.kind(c) != K::SEMICOLON)
                .last()
        }
    })
    .collect()
}
pub(super) fn redundant_parentheses(t: Syntax, _: &Config, out: &mut Edits) {
    let mut exposed: HashSet<N> = HashSet::new();
    for o in t.scan([K::PARENTHESIZED]) {
        if t.parent_kind(o) == Some(K::PARENTHESIZED)
            || (!exposed.is_empty() && t.tree.last_child(o).is_some_and(|l| exposed.contains(&l)))
        {
            continue;
        }
        let (mut last, mut second) = (o, None);
        while let Some(x) = t.expr(last).filter(|&x| t.kind(x) == K::PARENTHESIZED) {
            second.get_or_insert(x);
            last = x
        }
        let Some(c) = t.expr(last) else { continue };
        let commented = |p: N| t.comments_in(p).any(|x| !t.all(c).contains(&x));
        if redundant_paren(t, o, c, commented(o)) {
            exposed.extend(t.unnested(c, |x| all_brackets(t.kind(x))));
            out.push(edit(
                t.start(o),
                t.start(c),
                word_sep(t.char_before(t.start(o))),
            ));
            out.push(edit(t.end(c), t.end(o), word_sep(t.char_at(t.end(o)))));
            out.extend(t.breaks_to_spaces(c, all_brackets));
        } else if let Some(s) = second
            && !commented(s)
        {
            out.push(edit(t.start(s), t.start(c), ""));
            out.push(edit(t.end(c), t.end(s), ""))
        }
    }
}
fn paren_position(t: Syntax, n: N) -> Option<Pos> {
    let p = t.parent(n)?;
    use Pos::*;
    match t.kind(p) {
        K::VALUE_ARGUMENT
        | K::INDICES
        | K::CONDITION
        | K::LOOP_RANGE
        | K::LONG_STRING_TEMPLATE_ENTRY => Some(Delimited),
        K::THEN | K::ELSE | K::BLOCK | K::SCRIPT_INITIALIZER => Some(Statement),
        K::WHEN => (t.expr(p) == Some(n)).then_some(Delimited),
        K::WHEN_CONDITION_EXPRESSION | K::WHEN_CONDITION_IN_RANGE => Some(WhenCondition),
        K::WHEN_ENTRY => (t.expr(p) == Some(n)).then_some(Statement),
        K::VALUE_PARAMETER => (t.after_eq(p) == Some(n)).then_some(Delimited),
        K::BINARY_EXPRESSION => {
            (is_assign_op(t.op_token(p)) && t.right(p) == Some(n)).then_some(Value)
        }
        K::PROPERTY_DELEGATE | K::RETURN | K::THROW => Some(Value),
        _ => is_value_of(t, p, n).then_some(Value),
    }
}
fn redundant_paren(t: Syntax, o: N, c: N, commented: bool) -> bool {
    let Some(pos) = paren_position(t, o) else {
        return false;
    };
    if commented || t.is_infix_chain(Some(c)) {
        return false;
    }
    let edge = left_edge(t, c);
    if !no_labels(t, &edge)
        || t.is_assignment(c)
        || t.unnested(c, |x| all_brackets(t.kind(x)) && !t.branch_brace(x))
            .iter()
            .any(|&x| t.is_cmt(x))
        || exposes_type_arguments(t, o, c)
    {
        return false;
    }
    if pos == Pos::Delimited {
        return true;
    }
    if !closes_before(t, c, o) {
        return false;
    }
    match pos {
        Pos::WhenCondition => {
            let prev = t.parent(o).and_then(|c| {
                let w = t.parent(c).filter(|&w| t.kind(w) == K::WHEN_ENTRY)?;
                if t.kids(w).find(|&x| is_when_condition(t.kind(x))) != Some(c) {
                    return None;
                }
                std::iter::successors(t.prev(w), |&x| t.prev(x))
                    .find(|&x| t.kind(x) == K::WHEN_ENTRY)
                    .and_then(|x| t.expr(x))
            });
            starts_statement(t, o, c, &edge, prev, None)
        }
        Pos::Statement => {
            let kw = |x: N| {
                unwrapped(t, x).is_some_and(|x| {
                    t.kind(x) == K::REFERENCE_EXPRESSION && soft_keyword(t.ref_name(x))
                })
            };
            let mut prev = sibling(t, o, false);
            while let Some(x) = prev.filter(|&x| kw(x)) {
                prev = sibling(t, x, false)
            }
            !open_result(t, Some(c)) && starts_statement(t, o, c, &edge, prev, sibling(t, o, true))
        }
        _ => true,
    }
}
fn exposes_type_arguments(t: Syntax, o: N, c: N) -> bool {
    let has = |k: K| {
        t.all(c)
            .any(|x| t.kind(x) == k && t.parent_kind(x) == Some(K::OPERATION_REFERENCE))
    };
    let (gt, lt) = (has(K::GT), has(K::LT));
    let angle = |s: N, f: &dyn Fn(N) -> bool| {
        t.parent(s)
            .is_some_and(|p| t.all(p).any(|x| matches!(t.kind(x), K::LT | K::GT) && f(x)))
    };
    (gt && t
        .code_before(o)
        .filter(|&b| t.list_separator(Some(b)))
        .is_some_and(|b| angle(b, &|x| t.end(x) <= t.start(b))))
        || (lt
            && t.code_after(o)
                .filter(|&a| t.list_separator(Some(a)))
                .is_some_and(|a| angle(a, &|x| t.start(x) >= t.end(a))))
}
fn closes_before(t: Syntax, c: N, o: N) -> bool {
    let Some(after) = t.code_after(o) else {
        return true;
    };
    let edge = right_edge(t, c);
    let any = |f: &dyn Fn(N) -> bool| edge.iter().any(|&x| f(x));
    let next = std::iter::successors(Some(after), |&x| t.code_after(x))
        .find(|&x| t.kind(x) != K::SEMICOLON);
    !(t.is(next, K::ELSE_KEYWORD)
        && !t.is(t.code_after(next.unwrap()), K::ARROW)
        && any(&|x| t.kind(x) == K::IF && t.expr_under(x, K::ELSE).is_none()))
        && !(t.is(next, K::IDENTIFIER)
            && matches!(t.text(next.unwrap()), "catch" | "finally")
            && any(&|x| t.kind(x) == K::TRY && !t.has(x, K::FINALLY)))
        && !((t.kind(after) == K::LBRACE
            || t.ancestors(after)
                .take_while(|&x| t.start(x) == t.start(after))
                .any(|x| {
                    t.unlabeled(x)
                        .is_some_and(|x| t.kind(x) == K::LAMBDA_EXPRESSION)
                }))
            && any(&|x| t.kind(x) == K::CALL_EXPRESSION))
        && !(t.kind(after) == K::ARROW
            && any(&|x| t.kind(x) == K::TYPE_REFERENCE && t.clashes_with_arrow(x)))
}
fn unwrapped(t: Syntax, n: N) -> Option<N> {
    match t.kind(n) {
        K::SCRIPT_INITIALIZER | K::PARENTHESIZED => unwrapped(t, t.expr(n)?),
        _ => Some(n),
    }
}
fn sibling(t: Syntax, n: N, forward: bool) -> Option<N> {
    let s = t
        .parent(n)
        .filter(|&p| t.kind(p) == K::SCRIPT_INITIALIZER)
        .unwrap_or(n);
    let step = |x: N| if forward { t.next(x) } else { t.prev(x) };
    let x = std::iter::successors(step(s), |&x| step(x))
        .find(|&x| !t.trivia(x) && t.kind(x) != K::SEMICOLON)?;
    match t.kind(x) {
        K::SCRIPT_INITIALIZER => t.expr(x),
        k if is_expr(k) => Some(x),
        _ => None,
    }
}
fn starts_statement(
    t: Syntax,
    o: N,
    c: N,
    edge: &[N],
    previous: Option<N>,
    next: Option<N>,
) -> bool {
    let first = *edge.last().unwrap();
    let function = edge.iter().copied().find(|&x| t.kind(x) == K::FUN);
    let kw = (t.kind(first) == K::IDENTIFIER && soft_keyword(t.text(first))).then(|| t.text(first));
    let name = t.kind(c) == K::REFERENCE_EXPRESSION;
    let continues = kw.is_some_and(|w| match previous {
        Some(p) if is_class_or_object(t.kind(p)) => true,
        Some(p) if is_decl(t.kind(p)) => {
            matches!(w, "get" | "set" | "by" | "where" | "constructor")
                || name
                || t.code_after(if name { o } else { first })
                    .is_some_and(|a| matches!(t.kind(a), K::IDENTIFIER | K::AT))
        }
        p if matches!(w, "catch" | "finally") => p
            .and_then(|p| unwrapped(t, p))
            .is_some_and(|p| right_edge(t, p).iter().any(|&x| t.kind(x) == K::TRY)),
        _ => false,
    });
    let modifies = kw.is_some()
        && name
        && next.is_some_and(|n| {
            left_edge(t, n)
                .iter()
                .any(|&x| is_decl(t.kind(x)) || t.kind(x) == K::OBJECT_LITERAL)
        });
    t.kind(first) != K::LBRACE
        && !continues
        && !modifies
        && function.is_none_or(|f| f == c && t.name(f).is_none())
}
fn open_result(t: Syntax, n: Option<N>) -> bool {
    let Some(n) = n else { return false };
    match t.kind(n) {
        K::IF => {
            let x = t.expr_under(n, K::ELSE);
            x.is_none() || open_result(t, t.expr_under(n, K::THEN)) || open_result(t, x)
        }
        K::WHEN => {
            !t.of(n, K::WHEN_ENTRY).any(|w| {
                t.has(w, K::ELSE_KEYWORD) && !t.has(w, K::WHEN_ENTRY_GUARD) && t.expr(w).is_some()
            }) || t.of(n, K::WHEN_ENTRY).any(|w| open_result(t, t.expr(w)))
        }
        K::TRY => {
            open_result(t, t.find(n, K::BLOCK))
                || t.of(n, K::CATCH).any(|c| open_result(t, t.expr(c)))
        }
        K::BLOCK => open_result(t, t.statements(n).next_back()),
        K::ANNOTATED_EXPRESSION | K::LABELED_EXPRESSION => open_result(t, t.expr(n)),
        _ => false,
    }
}
pub(super) fn empty_annotation_parentheses(t: Syntax, _: &Config, out: &mut Edits) {
    for a in t.scan([K::ANNOTATION_ENTRY]) {
        let (Some(l), Some(c)) = (t.arg_list(a), t.find(a, K::CONSTRUCTOR_CALLEE)) else {
            continue;
        };
        if t.has(l, K::VALUE_ARGUMENT) {
            continue;
        }
        let (s, z) = (t.end(c), t.end(l));
        if t.comments_in(a).any(|x| (s..z).contains(&t.start(x))) {
            continue;
        }
        if let Some(n) = t.code_after(a) {
            let k = t.kind(n);
            let function = || {
                t.parent(n).is_some_and(|p| {
                    t.kind(p) == K::VALUE_PARAMETER_LIST
                        && t.parent_kind(p) == Some(K::FUNCTION_TYPE)
                        && t.first(p) == Some(n)
                })
            };
            if matches!(k, K::LT | K::DOT | K::SAFE_ACCESS | K::EXCL)
                || (k == K::LPAR && !function())
            {
                continue;
            }
        }
        out.push(edit(
            s,
            z,
            if t.char_at(z).is_none_or(|c| ws_char(c) || c == ']') {
                ""
            } else {
                " "
            },
        ));
    }
}
