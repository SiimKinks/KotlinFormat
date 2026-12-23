use super::query::{before_companion_block, starts_lambda, word_sep};
use super::{Config, Edits, edit};
use crate::{text::has_nl, tree::*};
use std::collections::HashSet;

pub(super) fn semicolons(t: Syntax, _: &Config, out: &mut Edits) {
    let semis: Vec<N> = t
        .tree
        .find_kinds(0, [], [K::SEMICOLON])
        .filter(|&s| removable_semicolon(t, s))
        .collect();
    if semis.is_empty() {
        return;
    }
    let starts: HashSet<usize> = semis.iter().map(|&s| t.start(s)).collect();
    let b = t.src.as_bytes();
    for &s in &semis {
        let at = t.start(s);
        let ls = t.src[..at].rfind('\n').map_or(0, |i| i + 1);
        let le = t.src[at..].find('\n').map_or(t.src.len(), |i| at + i);
        let line = &b[ls..le];
        let alone = line.iter().all(|c| b" \t;".contains(c))
            && line
                .iter()
                .enumerate()
                .all(|(i, &c)| c != b';' || starts.contains(&(ls + i)));
        if !alone {
            let rep = if t.parent_kind(s) == Some(K::THEN) {
                word_sep(t.char_at(at + 1))
            } else if semicolon_ends_line(t, s) || b[ls..at].iter().all(|c| b" \t".contains(c)) {
                ""
            } else {
                "\n"
            };
            out.push(edit(at, at + 1, rep));
        } else if !b[ls..at].contains(&b';') {
            out.push(edit(ls, (le + 1).min(b.len()), ""))
        }
    }
}
fn removable_semicolon(t: Syntax, s: N) -> bool {
    let p = t.parent(s).unwrap();
    let pk = t.kind(p);
    let not_trivia = |x: &N| !t.trivia(*x);
    if let Some(prev) = t.leaves_before(s).find(not_trivia)
        && let Some(o) = t.parent(prev)
    {
        let ends_empty = match t.kind(o) {
            k if is_loop(k) => t.kind(prev) == K::RPAR && t.expr_under(o, K::BODY).is_none(),
            K::IF => match t.kind(prev) {
                K::RPAR => t.expr_under(o, K::THEN).is_none(),
                K::ELSE_KEYWORD => t.expr_under(o, K::ELSE).is_none(),
                _ => false,
            },
            _ => false,
        };
        if ends_empty {
            return false;
        }
    }
    let next = t.leaves_after(s).find(not_trivia);
    let closes =
        |body: N| next.is_some_and(|n| t.kind(n) == K::RBRACE && t.parent(n) == Some(body));
    let lambda = || next.is_some_and(|n| starts_lambda(t, n, true));
    let enum_body = t
        .parent(p)
        .is_some_and(|c| is_class(t.kind(c)) && t.has_modifier(c, K::ENUM_KEYWORD));
    if enum_body
        && !t.has(p, K::ENUM_ENTRY)
        && !std::iter::successors(t.prev(s), |&x| t.prev(x))
            .any(|x| is_decl(t.kind(x)) || t.kind(x) == K::SEMICOLON)
    {
        return closes(p);
    }
    let bodyless = || {
        std::iter::successors(t.prev(s), |&x| t.prev(x))
            .find(|&x| !t.trivia(x))
            .is_some_and(|d| is_class_or_object(t.kind(d)) && !t.has(d, K::CLASS_BODY))
    };
    if before_companion_block(t, s) && bodyless() {
        return false;
    }
    match pk {
        K::THEN => true,
        K::PROPERTY_ACCESSOR => next.is_some_and(|n| {
            t.ancestors(n)
                .find(|&a| t.kind(a) == K::PROPERTY_ACCESSOR)
                .is_some_and(|a| t.parent(a) == t.parent(p) && t.start(a) == t.start(n))
        }),
        K::ENUM_ENTRY => closes(t.parent(p).unwrap()),
        K::WHEN => !lambda(),
        K::BLOCK
        | K::CLASS_BODY
        | K::PROPERTY
        | K::FUN
        | K::TYPEALIAS
        | K::PACKAGE_DIRECTIVE
        | K::IMPORT_DIRECTIVE => {
            !next.is_some_and(|n| {
                matches!(
                    t.kind(n),
                    K::LBRACE | K::LPAR | K::LBRACKET | K::PLUSPLUS | K::MINUSMINUS
                )
            }) && !lambda()
        }
        _ if p == 0 => {
            !next.is_some_and(|n| {
                matches!(
                    t.kind(n),
                    K::LBRACE | K::LPAR | K::LBRACKET | K::PLUSPLUS | K::MINUSMINUS
                )
            }) && !lambda()
        }
        _ => false,
    }
}
fn semicolon_ends_line(t: Syntax, s: N) -> bool {
    t.leaves_after(s)
        .find(|&x| {
            let k = t.kind(x);
            k != K::BLOCK_COMMENT && (!is_ws(k) || has_nl(t.text(x)))
        })
        .is_none_or(|x| matches!(t.kind(x), K::WHITE_SPACE | K::EOL_COMMENT | K::RBRACE))
}
