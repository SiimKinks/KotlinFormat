use super::{Edit, e};
use crate::tree::*;

pub(super) fn soft_keyword(s: &str) -> bool {
    matches!(
        s,
        "abstract"
            | "actual"
            | "all"
            | "annotation"
            | "by"
            | "catch"
            | "companion"
            | "const"
            | "constructor"
            | "context"
            | "contract"
            | "crossinline"
            | "data"
            | "delegate"
            | "dynamic"
            | "enum"
            | "expect"
            | "external"
            | "field"
            | "file"
            | "final"
            | "finally"
            | "get"
            | "import"
            | "infix"
            | "init"
            | "inline"
            | "inner"
            | "internal"
            | "lateinit"
            | "noinline"
            | "open"
            | "operator"
            | "out"
            | "override"
            | "param"
            | "private"
            | "property"
            | "protected"
            | "public"
            | "receiver"
            | "reified"
            | "sealed"
            | "set"
            | "setparam"
            | "suspend"
            | "tailrec"
            | "value"
            | "vararg"
            | "where"
            | "in"
            | "fun"
    )
}
pub(super) fn modifier_text(s: &str) -> bool {
    soft_keyword(s)
        && !matches!(
            s,
            "all"
                | "by"
                | "catch"
                | "constructor"
                | "context"
                | "contract"
                | "delegate"
                | "dynamic"
                | "field"
                | "file"
                | "finally"
                | "get"
                | "import"
                | "init"
                | "param"
                | "property"
                | "receiver"
                | "set"
                | "setparam"
                | "where"
        )
}
pub(super) fn is_body_container(k: K) -> bool {
    matches!(k, K::THEN | K::ELSE | K::BODY)
}
pub(super) fn with_body(k: K) -> bool {
    matches!(
        k,
        K::FUN
            | K::FUNCTION_LITERAL
            | K::PRIMARY_CONSTRUCTOR
            | K::SECONDARY_CONSTRUCTOR
            | K::PROPERTY_ACCESSOR
    )
}
pub(super) fn all_brackets(k: K) -> bool {
    matches!(
        k,
        K::LPAR | K::RPAR | K::LBRACKET | K::RBRACKET | K::LBRACE | K::RBRACE
    )
}
pub(super) fn just_braces(k: K) -> bool {
    matches!(k, K::LBRACE | K::RBRACE)
}
impl<'a> T<'a> {
    pub fn scan<const X: usize>(self, kinds: [K; X]) -> impl Iterator<Item = N> + 'a {
        self.t.find_kinds(0, kinds, [])
    }
    pub(super) fn is_leaf(self, n: N) -> bool {
        self.t.is_token(n) || self.kind(n) == K::DOC_COMMENT
    }
    pub fn next_leaf(self, n: N) -> Option<N> {
        (self.t.subtree_end(n)..self.t.len() as N).find(|&i| self.is_leaf(i))
    }
    pub fn prev_leaf(self, n: N) -> Option<N> {
        let i = (0..n).rev().find(|&i| self.t.is_token(i))?;
        if self.kind(i) != K::KDOC_END {
            return Some(i);
        }
        std::iter::successors(Some(i), |&x| self.parent(x))
            .find(|&x| self.kind(x) == K::DOC_COMMENT)
    }
    pub(super) fn leaves_after(self, n: N) -> impl Iterator<Item = N> + 'a {
        std::iter::successors(self.next_leaf(n), move |&x| self.next_leaf(x))
    }
    pub(super) fn leaves_before(self, n: N) -> impl Iterator<Item = N> + 'a {
        std::iter::successors(self.prev_leaf(n), move |&x| self.prev_leaf(x))
    }
    pub(super) fn trivia(self, n: N) -> bool {
        let k = self.kind(n);
        is_ws(k) || is_comment(k)
    }
    pub(super) fn is_code(self, n: N) -> bool {
        !self.trivia(n) && !self.empty(n)
    }
    pub(super) fn branch_brace(self, n: N) -> bool {
        just_braces(self.kind(n))
            && self
                .parent(n)
                .is_some_and(|b| self.kind(b) == K::BLOCK && self.single_branch(b))
    }
    pub(super) fn code_before(self, n: N) -> Option<N> {
        self.leaves_before(n)
            .find(|&x| self.is_code(x) && !self.branch_brace(x))
    }
    pub(super) fn code_after(self, n: N) -> Option<N> {
        self.leaves_after(n)
            .find(|&x| self.is_code(x) && !self.branch_brace(x))
    }
    pub(super) fn statements(self, b: N) -> impl DoubleEndedIterator<Item = N> {
        self.kids(b)
            .filter(|&c| is_expr(self.kind(c)))
            .collect::<Vec<_>>()
            .into_iter()
    }
    pub(super) fn single(self, b: N) -> Option<N> {
        let mut i = self.kids(b).filter(|&c| is_expr(self.kind(c)));
        let a = i.next();
        if i.next().is_some() { None } else { a }
    }
    pub(super) fn single_branch(self, b: N) -> bool {
        self.parent(b)
            .is_some_and(|p| is_body_container(self.kind(p)) && self.pk(p) == Some(K::IF))
            && self.single(b).is_some()
    }
    pub(super) fn unnested(self, n: N, brackets: fn(K) -> bool) -> Vec<N> {
        let (mut out, mut depth, mut i, end) = (vec![], 0, n, self.t.subtree_end(n));
        while i < end {
            let k = self.kind(i);
            if k == K::STRING_TEMPLATE {
                i = self.t.subtree_end(i);
                continue;
            }
            if self.is_leaf(i) {
                if brackets(k) {
                    if matches!(k, K::LPAR | K::LBRACKET | K::LBRACE) {
                        depth += 1
                    } else {
                        depth -= 1
                    }
                }
                if depth == 0 {
                    out.push(i)
                }
                i = self.t.subtree_end(i);
            } else {
                i += 1
            }
        }
        out
    }
    pub(super) fn breaks_to_spaces(self, n: N, brackets: fn(K) -> bool) -> Vec<Edit> {
        self.unnested(n, brackets)
            .into_iter()
            .filter(|&x| is_ws(self.kind(x)) && has_nl(self.text(x)))
            .map(|x| e(self.start(x), self.end(x), " "))
            .collect()
    }
    pub(super) fn has_token(self, n: N, a: K, b: K) -> bool {
        self.all(n).any(|i| {
            let k = self.kind(i);
            k == a || k == b
        })
    }
    pub(super) fn clashes_with_arrow(self, ty: N) -> bool {
        self.text(ty).ends_with(')') || self.has_token(ty, K::ARROW, K::ARROW)
    }
    pub(super) fn angle(self, n: N) -> bool {
        self.has_token(n, K::LT, K::GT)
    }
    pub(super) fn list_separator(self, n: Option<N>) -> bool {
        n.is_some_and(|x| matches!(self.kind(x), K::COMMA | K::ARROW))
    }
    pub(super) fn char_before(self, at: usize) -> Option<char> {
        self.src[..at].chars().next_back()
    }
    pub(super) fn char_at(self, at: usize) -> Option<char> {
        self.src[at..].chars().next()
    }
    pub(super) fn closed_right(self, n: Option<N>) -> bool {
        let Some(n) = n else { return false };
        match self.kind(n) {
            K::BINARY_EXPRESSION => self.closed_right(self.right(n)),
            K::PREFIX_EXPRESSION => self.closed_right(self.unary_base(n)),
            K::IS_EXPRESSION
            | K::BINARY_WITH_TYPE
            | K::POSTFIX_EXPRESSION
            | K::CALL_EXPRESSION
            | K::ARRAY_ACCESS_EXPRESSION
            | K::PARENTHESIZED
            | K::STRING_TEMPLATE
            | K::THIS_EXPRESSION
            | K::SUPER_EXPRESSION
            | K::WHEN
            | K::LAMBDA_EXPRESSION
            | K::OBJECT_LITERAL
            | K::TRY
            | K::CALLABLE_REFERENCE_EXPRESSION
            | K::CLASS_LITERAL_EXPRESSION
            | K::COLLECTION_LITERAL_EXPRESSION => true,
            k => is_qualified(k) || is_simple_name(k) || is_constant(k),
        }
    }
    pub(super) fn import_list(self) -> Option<N> {
        self.find(0, K::IMPORT_LIST)
    }
    pub(super) fn qualified_name(self, n: N) -> Option<String> {
        match self.kind(n) {
            K::DOT_QUALIFIED_EXPRESSION => {
                let a = self.qualified_name(self.receiver(n));
                let b = self.selector(n).and_then(|s| self.qualified_name(s));
                Some([a, b].into_iter().flatten().collect::<Vec<_>>().join("."))
            }
            K::REFERENCE_EXPRESSION => Some(self.ref_name(n).to_string()),
            _ => None,
        }
    }
    pub(super) fn last_name(self, n: N) -> Option<&'a str> {
        match self.kind(n) {
            K::DOT_QUALIFIED_EXPRESSION => self.last_name(self.selector(n)?),
            K::REFERENCE_EXPRESSION => Some(self.ref_name(n)),
            _ => None,
        }
    }
    pub(super) fn import_alias(self, i: N) -> Option<&'a str> {
        self.name(self.find(i, K::IMPORT_ALIAS)?)
    }
    pub(super) fn imported_name(self, i: N) -> Option<&'a str> {
        if self.has(i, K::MUL) {
            None
        } else {
            self.import_alias(i)
                .or_else(|| self.last_name(self.expr(i)?))
        }
    }
    pub(super) fn shadows(self, name: &str, fq: &str) -> bool {
        self.scan([
            K::CLASS,
            K::ENUM_ENTRY,
            K::OBJECT_DECLARATION,
            K::TYPEALIAS,
            K::TYPE_PARAMETER,
        ])
        .any(|d| self.class_name(d) == Some(name))
            || self.import_list().is_some_and(|l| {
                self.of(l, K::IMPORT_DIRECTIVE).any(|i| {
                    self.imported_name(i) == Some(name)
                        && self.expr(i).and_then(|r| self.qualified_name(r)).as_deref() != Some(fq)
                })
            })
    }
    pub(super) fn class_name(self, d: N) -> Option<&'a str> {
        self.name(d).or_else(|| {
            (self.kind(d) == K::OBJECT_DECLARATION
                && self.has_modifier(d, K::COMPANION_KEYWORD)
                && self.parent(d) != Some(0))
            .then_some("Companion")
        })
    }
    pub(super) fn containing_class(self, n: N) -> Option<N> {
        let p = self.parent(n)?;
        match self.kind(p) {
            K::CLASS_BODY => self.parent(p).and_then(|c| match self.kind(c) {
                K::COMPANION_BLOCK => self.containing_class(c),
                k => is_class_or_object(k).then_some(c),
            }),
            k if is_class_or_object(k) => Some(p),
            K::VALUE_PARAMETER_LIST => self
                .parent(p)
                .filter(|&c| self.kind(c) == K::PRIMARY_CONSTRUCTOR)
                .and_then(|c| self.containing_class(c)),
            K::DESTRUCTURING_DECLARATION if self.kind(n) == K::DESTRUCTURING_DECLARATION_ENTRY => {
                self.containing_class(p)
            }
            _ => None,
        }
    }
    pub(super) fn is_expect(self, n: N) -> bool {
        self.has_modifier(n, K::EXPECT_KEYWORD)
            || self.containing_class(n).is_some_and(|c| self.is_expect(c))
    }
    pub(super) fn secondary_constructors(self, c: N) -> bool {
        self.find(c, K::CLASS_BODY)
            .is_some_and(|b| self.has(b, K::SECONDARY_CONSTRUCTOR))
    }
    pub(super) fn type_after_colon(self, n: N) -> Option<N> {
        let mut x = self.find(n, K::COLON);
        while let Some(y) = x {
            if self.kind(y) == K::TYPE_REFERENCE {
                return x;
            }
            x = self.next(y)
        }
        None
    }
    pub(super) fn body_expr(self, d: N) -> Option<N> {
        match self.kind(d) {
            K::PRIMARY_CONSTRUCTOR => None,
            K::SECONDARY_CONSTRUCTOR | K::FUNCTION_LITERAL => self.find(d, K::BLOCK),
            _ => self.expr(d),
        }
    }
    pub(super) fn body_block(self, d: N) -> Option<N> {
        self.body_expr(d).filter(|&b| self.kind(b) == K::BLOCK)
    }
    pub(super) fn accessors(self, p: N) -> Vec<N> {
        self.of(p, K::PROPERTY_ACCESSOR).collect()
    }
    pub(super) fn getter(self, p: N) -> Option<N> {
        self.of(p, K::PROPERTY_ACCESSOR)
            .find(|&a| self.has(a, K::GET_KEYWORD))
    }
    pub(super) fn property_local(self, p: N) -> bool {
        self.parent(p) != Some(0)
            && self.containing_class(p).is_none()
            && !self
                .parent(p)
                .is_some_and(|b| self.kind(b) == K::BLOCK && self.pk(b) == Some(K::SCRIPT))
    }
    pub(super) fn comments_in(self, n: N) -> impl Iterator<Item = N> + 'a {
        self.t.find_kinds(
            n,
            [],
            [
                K::DOC_COMMENT,
                K::EOL_COMMENT,
                K::BLOCK_COMMENT,
                K::SHEBANG_COMMENT,
            ],
        )
    }
    pub(super) fn left_edge_first(self, n: N) -> Vec<N> {
        std::iter::successors(Some(n), |&x| self.first(x)).collect()
    }
}
pub(super) fn word_sep(c: Option<char>) -> &'static str {
    if c.is_some_and(|c| c.is_alphanumeric() || c == '_') {
        " "
    } else {
        ""
    }
}
pub(super) fn overlaps(a: usize, b: usize, c: usize, d: usize) -> bool {
    a.max(c) <= b.min(d)
}
pub(super) fn starts_lambda(t: T, n: N, stop_at_entry: bool) -> bool {
    let s = t.start(n);
    std::iter::successors(Some(n), |&x| t.parent(x))
        .take_while(|&x| t.start(x) == s && !(stop_at_entry && t.kind(x) == K::WHEN_ENTRY))
        .any(|x| is_lambda(t, x))
}
fn is_lambda(t: T, n: N) -> bool {
    match t.kind(n) {
        K::LAMBDA_EXPRESSION => true,
        K::LABELED_EXPRESSION | K::ANNOTATED_EXPRESSION => t
            .expr(n)
            .is_some_and(|b| t.left_edge_first(b).into_iter().any(|x| is_lambda(t, x))),
        _ => false,
    }
}
pub(super) fn before_lambda(t: T, n: N) -> bool {
    t.code_after(n).is_some_and(|x| starts_lambda(t, x, false))
}
pub(super) fn before_companion_block(t: T, n: N) -> bool {
    t.code_after(n).is_some_and(|x| {
        t.kind(x) == K::COMPANION_KEYWORD
            && t.parent(x).and_then(|m| t.pk(m)) == Some(K::COMPANION_BLOCK)
    })
}
pub fn unlabeled(t: T, n: N) -> Option<N> {
    if matches!(t.kind(n), K::ANNOTATED_EXPRESSION | K::LABELED_EXPRESSION) {
        unlabeled(t, t.expr(n)?)
    } else {
        Some(n)
    }
}
pub(super) fn no_labels(t: T, edge: &[N]) -> bool {
    !edge
        .iter()
        .any(|&x| matches!(t.kind(x), K::ANNOTATED_EXPRESSION | K::LABELED_EXPRESSION))
}
pub(super) fn is_value_of(t: T, p: N, n: N) -> bool {
    match t.kind(p) {
        K::PROPERTY | K::DESTRUCTURING_DECLARATION => t.after_eq(p) == Some(n),
        K::FUNCTION_LITERAL => false,
        k if with_body(k) => t.body_expr(p) == Some(n),
        _ => false,
    }
}
