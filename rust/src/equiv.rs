use crate::{
    text::{collapse, has_nl, ws_char},
    tree::*,
};
enum Step {
    Visit(N),
    Close,
}
#[derive(PartialEq, Debug)]
pub enum Item<'a> {
    Open(K),
    Close,
    Leaf(K, &'a str),
    Comment(K, String),
    IfComment(K, String),
    Raw(K, String),
    Annotation(String),
}
fn key(t: Syntax, n: N) -> (K, String) {
    let s = t.text(n);
    let k = t.kind(n);
    let c = if k == K::DOC_COMMENT {
        let s = s.strip_prefix("/**").unwrap_or(s);
        let s = s.strip_suffix("*/").unwrap_or(s);
        s.split('\n')
            .enumerate()
            .map(|(i, l)| {
                if i == 0 {
                    l
                } else {
                    let l = l.trim_start_matches(ws_char);
                    l.strip_prefix('*').unwrap_or(l)
                }
            })
            .collect::<Vec<_>>()
            .join(" ")
    } else {
        s.to_string()
    };
    (k, collapse(c.trim_matches(ws_char)))
}
fn next_to_annotation(t: Syntax, n: N) -> bool {
    if t.kind(n) != K::EOL_COMMENT {
        return false;
    }
    let near = |f: &dyn Fn(N) -> Option<N>| {
        std::iter::successors(f(n), |&x| f(x))
            .find(|&x| {
                let k = t.kind(x);
                !is_ws(k) && !is_comment(k)
            })
            .is_some_and(|c| t.ancestors(c).any(|a| t.kind(a) == K::ANNOTATION_ENTRY))
    };
    near(&|x| t.prev_leaf(x)) || near(&|x| t.next_leaf(x))
}
fn braced(t: Syntax, n: N) -> Option<N> {
    if t.kind(n) != K::BLOCK || !matches!(t.parent_kind(n), Some(K::THEN | K::ELSE)) {
        return None;
    }
    let mut it = t.kids(n).filter(|&c| {
        let k = t.kind(c);
        !is_ws(k) && !is_comment(k) && !matches!(k, K::LBRACE | K::RBRACE)
    });
    let a = it.next()?;
    (it.next().is_none() && is_expr(t.kind(a))).then_some(a)
}
fn chain_comments(t: Syntax, n: N) -> Vec<N> {
    if t.kind(n) != K::IF || t.parent_kind(n) == Some(K::ELSE) {
        return vec![];
    }
    let mut v = vec![];
    let mut cur = Some(n);
    while let Some(i) = cur {
        v.extend(t.kids(i));
        cur = None;
        for c in t
            .kids(i)
            .filter(|&c| matches!(t.kind(c), K::THEN | K::ELSE))
        {
            v.extend(t.kids(c));
            for b in t.kids(c).filter(|&b| braced(t, b).is_some()) {
                v.extend(t.kids(b))
            }
            if t.kind(c) == K::ELSE && cur.is_none() {
                let mut it = t.of(c, K::IF);
                let a = it.next();
                cur = if it.next().is_some() { None } else { a }
            }
        }
    }
    v.extend(
        t.next(n)
            .and_then(|x| {
                if is_ws(t.kind(x)) && !has_nl(t.text(x)) {
                    t.next(x)
                } else {
                    Some(x)
                }
            })
            .filter(|&x| t.kind(x) == K::EOL_COMMENT),
    );
    v.retain(|&x| t.is_cmt(x) && !next_to_annotation(t, x));
    v
}
fn trailing_comma(t: Syntax, n: N) -> bool {
    t.kind(n) == K::COMMA
        && t.next_code(n).is_none_or(|x| {
            matches!(
                t.kind(x),
                K::RPAR | K::GT | K::RBRACKET | K::ARROW | K::SEMICOLON
            )
        })
}
fn before_logical(t: Syntax, n: N) -> bool {
    t.is_cmt(n)
        && t.parent_kind(n) == Some(K::BINARY_EXPRESSION)
        && std::iter::successors(t.next(n), |&x| t.next(x))
            .find(|&x| t.kind(x) == K::OPERATION_REFERENCE)
            .and_then(|o| t.first(o))
            .is_some_and(|x| matches!(t.kind(x), K::ANDAND | K::OROR))
}
fn trimmed(t: Syntax, n: N, margin: bool) -> String {
    let s: String = t
        .kids(n)
        .filter(|&c| !matches!(t.kind(c), K::OPEN_QUOTE | K::CLOSING_QUOTE))
        .map(|c| {
            if t.kind(c) == K::LITERAL_STRING_TEMPLATE_ENTRY {
                t.text(c)
            } else {
                "\0"
            }
        })
        .collect();
    let l: Vec<&str> = s.split('\n').collect();
    let blank = |x: &str| x.trim_matches(ws_char).is_empty();
    let last = l.len() - 1;
    let min = l
        .iter()
        .filter(|x| !blank(x))
        .map(|x| x.chars().take_while(|&c| ws_char(c)).count())
        .min()
        .unwrap_or(0);
    l.iter()
        .enumerate()
        .filter(|(i, x)| !((*i == 0 || *i == last) && blank(x)))
        .map(|(_, x)| {
            if margin {
                let y = x.trim_start_matches(ws_char);
                y.strip_prefix('|').unwrap_or(x).to_string()
            } else {
                x.chars().skip(min).collect()
            }
        })
        .collect::<Vec<_>>()
        .join("\n")
}
fn after_code(out: &[Item], skip: fn(&Item) -> bool) -> usize {
    out.iter().rposition(|x| !skip(x)).map_or(0, |i| i + 1)
}
pub fn flatten<'a>(t: Syntax<'a>) -> Vec<Item<'a>> {
    let mut out = Vec::with_capacity(t.tree.len());
    let mut anns: Vec<String> = vec![];
    let mut pooled: std::collections::HashSet<N> = Default::default();
    let mut st = vec![Step::Visit(0)];
    let has_comments = t
        .tree
        .find_kinds(
            0,
            [],
            [
                K::DOC_COMMENT,
                K::EOL_COMMENT,
                K::BLOCK_COMMENT,
                K::SHEBANG_COMMENT,
            ],
        )
        .next()
        .is_some();
    while let Some(p) = st.pop() {
        let Step::Visit(n) = p else {
            let at = after_code(&out, |x| matches!(x, Item::Comment(..)));
            out.insert(at, Item::Close);
            continue;
        };
        let k = t.kind(n);
        if is_ws(k) {
            continue;
        }
        let mut cc = if has_comments {
            chain_comments(t, n)
        } else {
            vec![]
        };
        cc.retain(|c| !pooled.contains(c));
        if !cc.is_empty() {
            let mut ks: Vec<_> = cc.iter().map(|&c| key(t, c)).collect();
            ks.sort_by(|a, b| (a.0 as u16, &a.1).cmp(&(b.0 as u16, &b.1)));
            out.extend(ks.into_iter().map(|(k, s)| Item::IfComment(k, s)));
            pooled.extend(cc)
        } else if pooled.contains(&n) {
            continue;
        }
        let at = st.len();
        if t.is_paren_infix_chain(n) {
            st.extend(
                t.kids(n)
                    .filter(|&c| !matches!(t.kind(c), K::LPAR | K::RPAR))
                    .map(Step::Visit),
            )
        } else if let Some(b) = braced(t, n) {
            st.extend(
                t.kids(n)
                    .filter(|&c| next_to_annotation(t, c))
                    .map(Step::Visit),
            );
            st.push(Step::Visit(b))
        } else if trailing_comma(t, n) {
        } else if next_to_annotation(t, n) {
            anns.push(collapse(t.text(n).trim_matches(ws_char)))
        } else if is_comment(k) {
            let (k, s) = key(t, n);
            let at = after_code(&out, |x| matches!(x, Item::Open(_)));
            out.insert(at, Item::Comment(k, s))
        } else if let Some(trim) = t.raw_string_trim(n) {
            out.push(Item::Raw(k, trimmed(t, n, trim == "trimMargin")));
            st.extend(
                t.kids(n)
                    .filter(|&c| t.kind(c) != K::LITERAL_STRING_TEMPLATE_ENTRY)
                    .map(Step::Visit),
            );
            st.push(Step::Close)
        } else if t.first(n).is_none() {
            out.push(Item::Leaf(k, t.text(n)))
        } else {
            out.push(Item::Open(k));
            let mut deferred = vec![];
            for c in t.kids(n) {
                if before_logical(t, c) {
                    deferred.push(c)
                } else {
                    st.push(Step::Visit(c))
                }
                if t.kind(c) == K::OPERATION_REFERENCE {
                    st.extend(deferred.iter().map(|&d| Step::Visit(d)))
                }
            }
            st.push(Step::Close);
        }
        st[at..].reverse();
    }
    anns.sort();
    out.extend(anns.into_iter().map(Item::Annotation));
    out
}
pub fn difference(a: Syntax, b: Syntax) -> Option<String> {
    let (x, y) = (flatten(a), flatten(b));
    let i = x
        .iter()
        .zip(&y)
        .position(|(p, q)| p != q)
        .or((x.len() != y.len()).then_some(x.len().min(y.len())))?;
    Some(format!(
        "node #{i}: expected {:?} but was {:?}",
        x.get(i),
        y.get(i)
    ))
}
