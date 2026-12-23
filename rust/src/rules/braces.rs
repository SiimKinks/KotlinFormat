use super::query::{
    before_lambda, is_body_container, is_value_of, starts_lambda, with_body, word_sep,
};
use super::{Config, Edits, edit};
use crate::{text::has_nl, tree::*};

fn when_is_statement(t: Syntax, w: N) -> bool {
    let Some(b) = t.parent(w).filter(|&b| t.kind(b) == K::BLOCK) else {
        return false;
    };
    let o = t.parent(b).unwrap();
    let ok = t.kind(o);
    t.statements(b).next_back() != Some(w)
        || with_body(ok)
        || ok == K::CLASS_INITIALIZER
        || (is_body_container(ok) && t.parent_kind(o).is_some_and(is_loop))
}
pub(super) fn when_braces(t: Syntax, _: &Config, out: &mut Edits) {
    for w in t.scan([K::WHEN_ENTRY]) {
        let Some(b) = t.expr(w).filter(|&b| t.kind(b) == K::BLOCK) else {
            continue;
        };
        let Some(s) = t.single(b) else { continue };
        let (Some(o), Some(c)) = (t.find(b, K::LBRACE), t.find(b, K::RBRACE)) else {
            continue;
        };
        if before_lambda(t, b) || t.kids(b).any(|x| x > o && x < c && t.is_cmt(x)) {
            continue;
        }
        let mut base = s;
        while matches!(
            t.kind(base),
            K::ANNOTATED_EXPRESSION | K::LABELED_EXPRESSION
        ) {
            match t.expr(base) {
                Some(x) => base = x,
                None => break,
            }
        }
        let k = t.kind(base);
        let alone = if k == K::LAMBDA_EXPRESSION || is_decl(k) {
            false
        } else if (k == K::BINARY_EXPRESSION && is_assign_op(t.op_token(base))) || is_loop(k) {
            when_is_statement(t, t.parent(w).unwrap())
        } else {
            true
        };
        if alone {
            out.push(edit(t.start(o), t.start(s), ""));
            out.push(edit(t.end(s), t.end(c), ""))
        }
    }
}
pub(super) fn loop_braces(t: Syntax, _: &Config, out: &mut Edits) {
    let needs = |l: N| {
        t.find(l, K::BODY).is_some_and(|c| {
            t.expr(c)
                .and_then(|b| t.unlabeled(b))
                .is_some_and(|b| t.kind(b) != K::BLOCK)
                && !t.kids(l).chain(t.kids(c)).any(|x| t.is_cmt(x))
        })
    };
    for l in t.scan([K::FOR, K::WHILE, K::DO_WHILE]) {
        if !needs(l) || t.ancestors(l).any(|a| is_loop(t.kind(a)) && needs(a)) {
            continue;
        }
        let b = t.expr_under(l, K::BODY).unwrap();
        let comment = t
            .next_leaf(b)
            .and_then(|n| {
                if is_ws(t.kind(n)) {
                    if has_nl(t.text(n)) {
                        None
                    } else {
                        t.next_leaf(n)
                    }
                } else {
                    Some(n)
                }
            })
            .filter(|&c| t.kind(c) == K::EOL_COMMENT);
        out.push(edit(t.start(b), t.start(b), "{ "));
        out.push(match comment {
            None => edit(t.end(b), t.end(b), " }"),
            Some(c) => edit(t.end(c), t.end(c), "\n}"),
        });
    }
}
fn unwrappable_if(t: Syntax, b: N) -> Option<N> {
    if t.kind(b) != K::BLOCK {
        return None;
    }
    let p = t.parent(b).filter(|&p| is_body_container(t.kind(p)))?;
    let i = t.parent(p).filter(|&i| t.kind(i) == K::IF)?;
    if t.expr_under(i, K::ELSE) != Some(b) || !t.has(b, K::LBRACE) || !t.has(b, K::RBRACE) {
        return None;
    }
    let inner = t.single(b).filter(|&x| t.kind(x) == K::IF)?;
    t.comments_in(b)
        .all(|c| t.all(inner).contains(&c))
        .then_some(inner)
}
fn dangles(t: Syntax, n: N) -> bool {
    match t.kind(n) {
        K::IF if t.expr_under(n, K::ELSE).is_none() => true,
        K::BLOCK => unwrappable_if(t, n).is_some_and(|i| dangles(t, i)),
        _ => t
            .kids(n)
            .filter(|&c| !t.trivia(c) && t.kind(c) != K::SEMICOLON)
            .last()
            .is_some_and(|c| dangles(t, c)),
    }
}
fn exhaustive(t: Syntax, i: N) -> bool {
    let Some(b) = t.expr_under(i, K::ELSE).and_then(|b| t.unlabeled(b)) else {
        return false;
    };
    match t.kind(b) {
        K::IF => exhaustive(t, b),
        K::BLOCK => unwrappable_if(t, b).is_none_or(|x| exhaustive(t, x)),
        _ => true,
    }
}
fn implicit_result(t: Syntax, n: N) -> bool {
    let Some(p) = t.parent(n) else { return false };
    match t.kind(p) {
        K::BLOCK => {
            t.statements(p).next_back() == Some(n) && {
                let o = t.parent(p).unwrap();
                match t.kind(o) {
                    K::FUNCTION_LITERAL | K::SCRIPT => true,
                    K::TRY => implicit_result(t, o),
                    K::CATCH => implicit_result(t, t.parent(o).unwrap()),
                    _ => implicit_result(t, p),
                }
            }
        }
        k if is_body_container(k) => t
            .parent(p)
            .is_some_and(|i| t.kind(i) == K::IF && implicit_result(t, i)),
        K::WHEN_ENTRY => t.expr(p) == Some(n) && implicit_result(t, t.parent(p).unwrap()),
        K::PARENTHESIZED
        | K::LABELED_EXPRESSION
        | K::ANNOTATED_EXPRESSION
        | K::SCRIPT_INITIALIZER => implicit_result(t, p),
        _ => false,
    }
}
pub(super) fn else_braces(t: Syntax, _: &Config, out: &mut Edits) {
    for o in t.scan([K::IF]) {
        let Some(b) = t.expr_under(o, K::ELSE).filter(|&b| t.kind(b) == K::BLOCK) else {
            continue;
        };
        let Some(i) = unwrappable_if(t, b) else {
            continue;
        };
        let after: Vec<N> = std::iter::successors(t.code_after(o), |&x| t.code_after(x))
            .filter(|&l| {
                !(t.kind(l) == K::RBRACE
                    && t.parent(l).is_some_and(|p| unwrappable_if(t, p).is_some()))
            })
            .scan(false, |done, x| {
                if *done {
                    None
                } else {
                    *done = t.kind(x) != K::SEMICOLON;
                    Some(x)
                }
            })
            .collect();
        let following = after.iter().copied().find(|&x| t.kind(x) != K::SEMICOLON);
        let semi = after.first().is_some_and(|&x| t.kind(x) == K::SEMICOLON);
        let attach = t.is(following, K::ELSE_KEYWORD)
            && (semi || !t.is(t.code_after(following.unwrap()), K::ARROW));
        let p = t.parent(o).unwrap();
        let position = match t.kind(p) {
            K::BINARY_EXPRESSION => is_assign_op(t.op_token(p)) && t.right(p) == Some(o),
            K::VALUE_ARGUMENT | K::LAMBDA_ARGUMENT => !t.has(p, K::MUL),
            K::WHEN_ENTRY => t.expr(p) == Some(o),
            K::BLOCK | K::RETURN | K::PARENTHESIZED => true,
            k if is_body_container(k) => true,
            _ => is_value_of(t, p, o),
        };
        if !position
            || (attach && dangles(t, i))
            || !(exhaustive(t, i) || !implicit_result(t, o))
            || (t.angle(i) && t.list_separator(following))
            || (!semi && following.is_some_and(|x| starts_lambda(t, x, false)))
        {
            continue;
        }
        out.push(edit(
            t.start(b),
            t.start(i),
            word_sep(t.char_before(t.start(b))),
        ));
        out.push(edit(t.end(i), t.end(b), word_sep(t.char_at(t.end(b)))));
    }
}
