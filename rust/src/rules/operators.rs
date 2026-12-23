use super::query::{is_body_container, is_value_of, just_braces, no_labels, word_sep};
use super::{Config, Edit, Edits, edit};
use crate::{text::ws_char, tree::*};

pub(super) fn negated_operators(t: Syntax, _: &Config, out: &mut Edits) {
    let mut breaks: Vec<Edit> = vec![];
    for p in t.scan([K::PREFIX_EXPRESSION]) {
        if t.op_token(p) != K::EXCL {
            continue;
        }
        let Some(x) = t
            .unary_base(p)
            .filter(|&b| t.kind(b) == K::PARENTHESIZED)
            .and_then(|b| t.expr(b))
        else {
            continue;
        };
        if !matches!(t.kind(x), K::IS_EXPRESSION | K::BINARY_EXPRESSION) {
            continue;
        }
        let op = t.op_ref(x);
        let neg = match t.op_token(x) {
            K::IS_KEYWORD => "!is",
            K::NOT_IS => "is",
            K::IN_KEYWORD => "!in",
            K::NOT_IN => "in",
            K::EQEQ => "!=",
            K::EXCLEQ => "==",
            K::EQEQEQ => "!==",
            K::EXCLEQEQEQ => "===",
            _ => continue,
        };
        let edge = t.left_edge_first(x);
        let safe = !t.any_comment(p)
            && negation_position(t, p)
            && no_labels(t, &edge)
            && t.kind(*edge.last().unwrap()) != K::LBRACE
            && t.closed_right(Some(x))
            && !(t.angle(x)
                && (t.list_separator(t.code_before(p)) || t.list_separator(t.code_after(p))))
            && !(t.kind(x) == K::IS_EXPRESSION
                && t.find(x, K::TYPE_REFERENCE)
                    .is_some_and(|y| t.clashes_with_arrow(y))
                && t.is(t.code_after(p), K::ARROW));
        if !safe {
            continue;
        }
        let sp = |c: Option<char>| if c.is_some_and(ws_char) { "" } else { " " };
        out.push(edit(
            t.start(p),
            t.start(x),
            word_sep(t.char_before(t.start(p))),
        ));
        out.push(edit(
            t.start(op),
            t.end(op),
            format!(
                "{}{neg}{}",
                sp(t.char_before(t.start(op))),
                sp(t.char_at(t.end(op)))
            ),
        ));
        out.push(edit(t.end(x), t.end(p), word_sep(t.char_at(t.end(p)))));
        for b in t.breaks_to_spaces(x, just_braces) {
            if !breaks.contains(&b) {
                breaks.push(b)
            }
        }
    }
    breaks.retain(|s| !out.iter().any(|x| x.start < s.end && s.start < x.end));
    out.extend(breaks);
}
fn negation_position(t: Syntax, n: N) -> bool {
    let Some(p) = t.parent(n) else { return false };
    match t.kind(p) {
        K::BINARY_EXPRESSION => match t.op_token(p) {
            K::ANDAND | K::OROR => true,
            k if is_assign_op(k) => t.right(p) == Some(n),
            _ => false,
        },
        k if is_body_container(k) => t.parent_kind(p) == Some(K::IF),
        K::CONDITION | K::RETURN | K::BLOCK | K::PARENTHESIZED | K::LONG_STRING_TEMPLATE_ENTRY => {
            true
        }
        K::VALUE_ARGUMENT | K::LAMBDA_ARGUMENT => !t.has(p, K::MUL),
        K::WHEN_CONDITION_EXPRESSION => t
            .parent(p)
            .and_then(|x| t.parent(x))
            .is_some_and(|w| t.kind(w) == K::WHEN && t.expr(w).is_none()),
        K::WHEN_ENTRY => t.expr(p) == Some(n),
        _ => is_value_of(t, p, n),
    }
}
pub(super) fn null_comparison(t: Syntax, _: &Config, out: &mut Edits) {
    for c in t.scan([K::BINARY_EXPRESSION]) {
        if !t.is(t.left(c), K::NULL)
            || !matches!(
                t.op_token(c),
                K::EQEQ | K::EXCLEQ | K::EQEQEQ | K::EXCLEQEQEQ
            )
        {
            continue;
        }
        let Some(o) = t.right(c).filter(|&o| t.kind(o) != K::NULL) else {
            continue;
        };
        let edge = t.left_edge_first(o);
        let plain = no_labels(t, &edge)
            && matches!(
                t.kind(*edge.last().unwrap()),
                K::IDENTIFIER
                    | K::THIS_KEYWORD
                    | K::SUPER_KEYWORD
                    | K::TRUE_KEYWORD
                    | K::FALSE_KEYWORD
                    | K::INTEGER_LITERAL
                    | K::FLOAT_LITERAL
                    | K::CHARACTER_LITERAL
                    | K::OPEN_QUOTE
                    | K::WHEN_KEYWORD
                    | K::OBJECT_KEYWORD
                    | K::TRY_KEYWORD
            );
        if t.any_comment(c)
            || !plain
            || !t.closed_right(Some(o))
            || (t.angle(o)
                && (t.list_separator(t.code_before(c)) || t.list_separator(t.code_after(c))))
        {
            continue;
        }
        out.push(edit(
            t.start(c),
            t.start(o),
            word_sep(t.char_before(t.start(c))),
        ));
        out.push(edit(
            t.end(o),
            t.end(o),
            format!(
                " {} null{}",
                t.text(t.op_ref(c)),
                word_sep(t.char_at(t.end(o)))
            ),
        ));
    }
}
