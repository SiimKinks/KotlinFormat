use crate::builder::Inference;
use crate::{call::collapse, tree::*};
use std::collections::HashSet;

#[derive(Debug, Clone, PartialEq)]
pub struct Edit {
    pub start: usize,
    pub end: usize,
    pub rep: String,
}
fn e(start: usize, end: usize, rep: impl Into<String>) -> Edit {
    Edit {
        start,
        end,
        rep: rep.into(),
    }
}
type Out = Vec<Edit>;

pub fn apply(text: &str, edits: &mut Out) -> String {
    edits.sort_by_key(|x| (x.start, x.end));
    for w in edits.windows(2) {
        assert!(
            w[0].end <= w[1].start,
            "overlapping edits {:?} {:?}",
            w[0],
            w[1]
        )
    }
    let mut s = String::with_capacity(text.len() + 64);
    let mut p = 0;
    for x in edits.iter() {
        s.push_str(&text[p..x.start]);
        s.push_str(&x.rep);
        p = x.end
    }
    s.push_str(&text[p..]);
    s
}

fn soft_keyword(s: &str) -> bool {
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
fn modifier_text(s: &str) -> bool {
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

fn is_body_container(k: K) -> bool {
    matches!(k, K::THEN | K::ELSE | K::BODY)
}
fn with_body(k: K) -> bool {
    matches!(
        k,
        K::FUN
            | K::FUNCTION_LITERAL
            | K::PRIMARY_CONSTRUCTOR
            | K::SECONDARY_CONSTRUCTOR
            | K::PROPERTY_ACCESSOR
    )
}
fn all_brackets(k: K) -> bool {
    matches!(
        k,
        K::LPAR | K::RPAR | K::LBRACKET | K::RBRACKET | K::LBRACE | K::RBRACE
    )
}
fn just_braces(k: K) -> bool {
    matches!(k, K::LBRACE | K::RBRACE)
}

impl<'a> T<'a> {
    pub fn scan<const X: usize>(self, kinds: [K; X]) -> impl Iterator<Item = N> + 'a {
        self.t.find_kinds(0, kinds, [])
    }
    fn is_leaf(self, n: N) -> bool {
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
    fn leaves_after(self, n: N) -> impl Iterator<Item = N> + 'a {
        std::iter::successors(self.next_leaf(n), move |&x| self.next_leaf(x))
    }
    fn leaves_before(self, n: N) -> impl Iterator<Item = N> + 'a {
        std::iter::successors(self.prev_leaf(n), move |&x| self.prev_leaf(x))
    }
    fn trivia(self, n: N) -> bool {
        let k = self.kind(n);
        is_ws(k) || is_comment(k)
    }
    fn is_code(self, n: N) -> bool {
        !self.trivia(n) && !self.empty(n)
    }
    fn branch_brace(self, n: N) -> bool {
        just_braces(self.kind(n))
            && self
                .parent(n)
                .is_some_and(|b| self.kind(b) == K::BLOCK && self.single_branch(b))
    }
    fn code_before(self, n: N) -> Option<N> {
        self.leaves_before(n)
            .find(|&x| self.is_code(x) && !self.branch_brace(x))
    }
    fn code_after(self, n: N) -> Option<N> {
        self.leaves_after(n)
            .find(|&x| self.is_code(x) && !self.branch_brace(x))
    }
    fn statements(self, b: N) -> impl DoubleEndedIterator<Item = N> {
        self.kids(b)
            .filter(|&c| is_expr(self.kind(c)))
            .collect::<Vec<_>>()
            .into_iter()
    }
    fn single(self, b: N) -> Option<N> {
        let mut i = self.kids(b).filter(|&c| is_expr(self.kind(c)));
        let a = i.next();
        if i.next().is_some() { None } else { a }
    }
    fn single_branch(self, b: N) -> bool {
        self.parent(b)
            .is_some_and(|p| is_body_container(self.kind(p)) && self.pk(p) == Some(K::IF))
            && self.single(b).is_some()
    }
    fn unnested(self, n: N, brackets: fn(K) -> bool) -> Vec<N> {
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
    fn breaks_to_spaces(self, n: N, brackets: fn(K) -> bool) -> Vec<Edit> {
        self.unnested(n, brackets)
            .into_iter()
            .filter(|&x| is_ws(self.kind(x)) && has_nl(self.text(x)))
            .map(|x| e(self.start(x), self.end(x), " "))
            .collect()
    }
    fn has_token(self, n: N, a: K, b: K) -> bool {
        self.all(n).any(|i| {
            let k = self.kind(i);
            k == a || k == b
        })
    }
    fn clashes_with_arrow(self, ty: N) -> bool {
        self.text(ty).ends_with(')') || self.has_token(ty, K::ARROW, K::ARROW)
    }
    fn angle(self, n: N) -> bool {
        self.has_token(n, K::LT, K::GT)
    }
    fn list_separator(self, n: Option<N>) -> bool {
        n.is_some_and(|x| matches!(self.kind(x), K::COMMA | K::ARROW))
    }
    fn char_before(self, at: usize) -> Option<char> {
        self.src[..at].chars().next_back()
    }
    fn char_at(self, at: usize) -> Option<char> {
        self.src[at..].chars().next()
    }
    fn closed_right(self, n: Option<N>) -> bool {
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
    fn import_list(self) -> Option<N> {
        self.find(0, K::IMPORT_LIST)
    }
    fn qualified_name(self, n: N) -> Option<String> {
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
    fn last_name(self, n: N) -> Option<&'a str> {
        match self.kind(n) {
            K::DOT_QUALIFIED_EXPRESSION => self.last_name(self.selector(n)?),
            K::REFERENCE_EXPRESSION => Some(self.ref_name(n)),
            _ => None,
        }
    }
    fn import_alias(self, i: N) -> Option<&'a str> {
        self.name(self.find(i, K::IMPORT_ALIAS)?)
    }
    fn imported_name(self, i: N) -> Option<&'a str> {
        if self.has(i, K::MUL) {
            None
        } else {
            self.import_alias(i)
                .or_else(|| self.last_name(self.expr(i)?))
        }
    }
    fn shadows(self, name: &str, fq: &str) -> bool {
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
    fn class_name(self, d: N) -> Option<&'a str> {
        self.name(d).or_else(|| {
            (self.kind(d) == K::OBJECT_DECLARATION
                && self.has_modifier(d, K::COMPANION_KEYWORD)
                && self.parent(d) != Some(0))
            .then_some("Companion")
        })
    }
    fn containing_class(self, n: N) -> Option<N> {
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
    fn is_expect(self, n: N) -> bool {
        self.has_modifier(n, K::EXPECT_KEYWORD)
            || self.containing_class(n).is_some_and(|c| self.is_expect(c))
    }
    fn secondary_constructors(self, c: N) -> bool {
        self.find(c, K::CLASS_BODY)
            .is_some_and(|b| self.has(b, K::SECONDARY_CONSTRUCTOR))
    }
    fn type_after_colon(self, n: N) -> Option<N> {
        let mut x = self.find(n, K::COLON);
        while let Some(y) = x {
            if self.kind(y) == K::TYPE_REFERENCE {
                return x;
            }
            x = self.next(y)
        }
        None
    }
    fn body_expr(self, d: N) -> Option<N> {
        match self.kind(d) {
            K::PRIMARY_CONSTRUCTOR => None,
            K::SECONDARY_CONSTRUCTOR | K::FUNCTION_LITERAL => self.find(d, K::BLOCK),
            _ => self.expr(d),
        }
    }
    fn body_block(self, d: N) -> Option<N> {
        self.body_expr(d).filter(|&b| self.kind(b) == K::BLOCK)
    }
    fn accessors(self, p: N) -> Vec<N> {
        self.of(p, K::PROPERTY_ACCESSOR).collect()
    }
    fn getter(self, p: N) -> Option<N> {
        self.of(p, K::PROPERTY_ACCESSOR)
            .find(|&a| self.has(a, K::GET_KEYWORD))
    }
    fn property_local(self, p: N) -> bool {
        self.parent(p) != Some(0)
            && self.containing_class(p).is_none()
            && !self
                .parent(p)
                .is_some_and(|b| self.kind(b) == K::BLOCK && self.pk(b) == Some(K::SCRIPT))
    }
    fn comments_in(self, n: N) -> impl Iterator<Item = N> + 'a {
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
    fn left_edge_first(self, n: N) -> Vec<N> {
        std::iter::successors(Some(n), |&x| self.first(x)).collect()
    }
}
fn word_sep(c: Option<char>) -> &'static str {
    if c.is_some_and(|c| c.is_alphanumeric() || c == '_') {
        " "
    } else {
        ""
    }
}
fn overlaps(a: usize, b: usize, c: usize, d: usize) -> bool {
    a.max(c) <= b.min(d)
}

pub type RuleFn = fn(T, &mut Out);
pub const RULES: [(&str, RuleFn); 25] = [
    ("redundantSemicolons", semicolons),
    ("expressionBody", expression_body),
    ("redundantType", redundant_type),
    ("emptyClassBody", empty_class_body),
    ("sortImports", sort_imports),
    ("clarifyingParentheses", clarifying_parentheses),
    ("redundantWhenBraces", when_braces),
    ("loopBraces", loop_braces),
    ("redundantTemplateBraces", template_braces),
    ("modifierOrder", modifier_order),
    ("redundantUnit", redundant_unit),
    ("emptyCallParentheses", empty_call_parentheses),
    ("redundantConstructorKeyword", constructor_keyword),
    ("emptyPrimaryConstructor", empty_primary_constructor),
    ("redundantReturn", redundant_return),
    ("unusedImports", unused_imports),
    ("negatedOperators", negated_operators),
    ("nullComparisonOrder", null_comparison),
    ("redundantElseBraces", else_braces),
    ("redundantParentheses", redundant_parentheses),
    ("redundantAccessorType", accessor_type),
    ("redundantAccessor", redundant_accessor),
    ("redundantAnyBound", any_bound),
    ("emptyAnnotationParentheses", empty_annotation_parentheses),
    ("numberLiteralCase", number_case),
];

fn starts_lambda(t: T, n: N, stop_at_entry: bool) -> bool {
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
fn before_lambda(t: T, n: N) -> bool {
    t.code_after(n).is_some_and(|x| starts_lambda(t, x, false))
}
fn before_companion_block(t: T, n: N) -> bool {
    t.code_after(n).is_some_and(|x| {
        t.kind(x) == K::COMPANION_KEYWORD
            && t.parent(x).and_then(|m| t.pk(m)) == Some(K::COMPANION_BLOCK)
    })
}

fn semicolons(t: T, out: &mut Out) {
    let semis: Vec<N> =
        t.t.find_kinds(0, [], [K::SEMICOLON])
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
            let rep = if t.pk(s) == Some(K::THEN) {
                word_sep(t.char_at(at + 1))
            } else if semicolon_ends_line(t, s) || b[ls..at].iter().all(|c| b" \t".contains(c)) {
                ""
            } else {
                "\n"
            };
            out.push(e(at, at + 1, rep));
        } else if !b[ls..at].contains(&b';') {
            out.push(e(ls, (le + 1).min(b.len()), ""))
        }
    }
}
fn removable_semicolon(t: T, s: N) -> bool {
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
fn semicolon_ends_line(t: T, s: N) -> bool {
    t.leaves_after(s)
        .find(|&x| {
            let k = t.kind(x);
            k != K::BLOCK_COMMENT && (!is_ws(k) || has_nl(t.text(x)))
        })
        .is_none_or(|x| matches!(t.kind(x), K::WHITE_SPACE | K::EOL_COMMENT | K::RBRACE))
}

fn expression_body(t: T, out: &mut Out) {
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
        out.push(e(t.start(b), t.start(x), "= "));
        out.push(e(t.end(x), t.end(b), ""));
    }
}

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
fn number_type(t: T, c: N) -> Option<&'static str> {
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
fn literal_type(t: T, x: N) -> Option<&'static str> {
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
fn redundant_type(t: T, out: &mut Out) {
    remove_types(t, out, true, Inference::NamedCalls)
}
pub fn remove_types(t: T, out: &mut Out, explicit: bool, inference: Inference) {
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
            p != 0 && t.kind(p) != K::CLASS_BODY && t.pk(p) != Some(K::SCRIPT)
        } else {
            t.property_local(d)
        };
        if explicit
            && !local
            && !t.has_modifier(d, K::PRIVATE_KEYWORD)
            && !t.has_modifier(d, K::INTERNAL_KEYWORD)
        {
            continue;
        }
        let colon = t.find(d, K::COLON).unwrap();
        let remove = e(t.start(colon), t.end(ty), "");
        let declared = collapse(t.text(ty));
        if Some(declared.as_str()) == literal_type(t, x) {
            out.push(remove);
            continue;
        }
        if inference == Inference::Literals {
            continue;
        }
        let trust = inference == Inference::Expressions && !t.has(d, K::VAR_KEYWORD);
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
fn self_typed(t: T, x: N) -> bool {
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
    t: T<'a>,
    ty: N,
    x: N,
    shadowed: &mut Option<Option<HashSet<&'a str>>>,
    remove: Edit,
    out: &mut Out,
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
        out.push(e(t.end(callee), t.end(callee), da))
    }
}
fn arguments_infer(t: T, call: N, ut: N, trust: bool) -> bool {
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
fn shadowed_names<'a>(t: T<'a>) -> Option<HashSet<&'a str>> {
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

fn empty_class_body(t: T, out: &mut Out) {
    for b in t.scan([K::CLASS_BODY]) {
        if t.parent(b).is_some_and(|o| {
            t.kind(o) == K::COMPANION_BLOCK
                || t.kind(o) == K::OBJECT_DECLARATION && t.pk(o) == Some(K::OBJECT_LITERAL)
        }) || before_lambda(t, b)
            || before_companion_block(t, b)
            || !t
                .kids(b)
                .all(|c| matches!(t.kind(c), K::WHITE_SPACE | K::LBRACE | K::RBRACE))
        {
            continue;
        }
        out.push(e(
            t.start(t.prev(b).filter(|&p| is_ws(t.kind(p))).unwrap_or(b)),
            t.end(b),
            "",
        ));
    }
}
fn sort_imports(t: T, out: &mut Out) {
    let Some(l) = t.import_list() else { return };
    let imports: Vec<N> = t.of(l, K::IMPORT_DIRECTIVE).collect();
    if imports.is_empty() || t.any_comment(l) {
        return;
    }
    let group = |i: N| {
        if t.has(i, K::IMPORT_ALIAS) {
            4
        } else {
            let p = format!(
                "{}.",
                t.expr(i)
                    .and_then(|r| t.qualified_name(r))
                    .unwrap_or("null".into())
            );
            ["java.", "javax.", "kotlin."]
                .iter()
                .position(|x| p.starts_with(x))
                .map_or(0, |i| i + 1)
        }
    };
    let cur: Vec<std::borrow::Cow<str>> = imports
        .iter()
        .map(|&i| {
            if t.text(i).starts_with("import ")
                && t.text(i)
                    .bytes()
                    .filter(|b| b.is_ascii_whitespace())
                    .count()
                    == 1
            {
                t.text(i).into()
            } else {
                t.compact_text(i).into()
            }
        })
        .collect();
    let mut sorted: Vec<(usize, &str)> = imports
        .iter()
        .zip(&cur)
        .map(|(&i, s)| (group(i), &**s))
        .collect();
    sorted.sort();
    sorted.dedup();
    if sorted.len() == cur.len() && sorted.iter().zip(&cur).all(|(a, b)| a.1 == b) {
        return;
    }
    out.push(e(
        t.start(l),
        t.end(l),
        sorted.iter().map(|s| s.1).collect::<Vec<_>>().join("\n"),
    ));
}
fn clarifying_parentheses(t: T, out: &mut Out) {
    for b in t.scan([K::BINARY_EXPRESSION]) {
        if t.op_token(b) != K::OROR {
            continue;
        }
        for o in [t.left(b), t.right(b)].into_iter().flatten() {
            if t.bin_op(o) == Some(K::ANDAND) {
                out.push(e(t.start(o), t.start(o), "("));
                out.push(e(t.end(o), t.end(o), ")"))
            }
        }
    }
}
fn when_is_statement(t: T, w: N) -> bool {
    let Some(b) = t.parent(w).filter(|&b| t.kind(b) == K::BLOCK) else {
        return false;
    };
    let o = t.parent(b).unwrap();
    let ok = t.kind(o);
    t.statements(b).next_back() != Some(w)
        || with_body(ok)
        || ok == K::CLASS_INITIALIZER
        || (is_body_container(ok) && t.pk(o).is_some_and(is_loop))
}
pub fn unlabeled(t: T, n: N) -> Option<N> {
    if matches!(t.kind(n), K::ANNOTATED_EXPRESSION | K::LABELED_EXPRESSION) {
        unlabeled(t, t.expr(n)?)
    } else {
        Some(n)
    }
}
fn when_braces(t: T, out: &mut Out) {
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
            out.push(e(t.start(o), t.start(s), ""));
            out.push(e(t.end(s), t.end(c), ""))
        }
    }
}
fn loop_braces(t: T, out: &mut Out) {
    let needs = |l: N| {
        t.find(l, K::BODY).is_some_and(|c| {
            t.expr(c)
                .and_then(|b| unlabeled(t, b))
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
        out.push(e(t.start(b), t.start(b), "{ "));
        out.push(match comment {
            None => e(t.end(b), t.end(b), " }"),
            Some(c) => e(t.end(c), t.end(c), "\n}"),
        });
    }
}
fn template_braces(t: T, out: &mut Out) {
    for x in t.scan([K::LONG_STRING_TEMPLATE_ENTRY]) {
        let Some(y) = t.expr(x) else { continue };
        let simple = (t.kind(y) == K::REFERENCE_EXPRESSION && !t.text(y).contains('`'))
            || (t.kind(y) == K::THIS_EXPRESSION && t.text(y) == "this");
        if !simple || !word_sep(t.char_at(t.end(x))).is_empty() || t.any_comment(x) {
            continue;
        }
        let open = t.first(x).map_or("", |f| t.text(f));
        out.push(e(
            t.start(x),
            t.end(x),
            format!("{}{}", &open[..open.len().saturating_sub(1)], t.text(y)),
        ));
    }
}
const ORDER: [&str; 28] = [
    "public",
    "protected",
    "private",
    "internal",
    "expect",
    "actual",
    "final",
    "open",
    "abstract",
    "sealed",
    "const",
    "external",
    "override",
    "lateinit",
    "tailrec",
    "vararg",
    "suspend",
    "inner",
    "enum",
    "annotation",
    "fun",
    "companion",
    "inline",
    "value",
    "infix",
    "operator",
    "data",
    "error",
];
fn modifier_order(t: T, out: &mut Out) {
    for l in t.scan([K::MODIFIER_LIST]) {
        let kw: Vec<(N, Option<usize>)> = t
            .kids(l)
            .filter(|&c| is_modifier(t.kind(c)) && t.kind(c) != K::FUN_KEYWORD)
            .map(|c| (c, ORDER.iter().position(|o| *o == t.text(c))))
            .collect();
        if kw.len() < 2
            || kw.iter().any(|k| k.1.is_none())
            || kw.windows(2).all(|w| w[0].1 <= w[1].1)
            || t.any_comment(l)
        {
            continue;
        }
        let mut s = kw.clone();
        s.sort_by_key(|x| x.1);
        for (a, b) in kw.iter().zip(&s) {
            if t.text(a.0) != t.text(b.0) {
                out.push(e(t.start(a.0), t.end(a.0), t.text(b.0)))
            }
        }
    }
}
fn redundant_unit(t: T, out: &mut Out) {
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
        if t.t
            .find_kinds(b, [K::RETURN], [])
            .any(|r| t.expr(r).is_some() && label_name(t, r).is_none_or(|l| labels.contains(&l)))
        {
            continue;
        }
        out.push(e(t.end(ps), t.end(ty), ""));
    }
    if !out.is_empty() && t.shadows("Unit", "kotlin.Unit") {
        out.clear()
    }
}
fn label_name<'a>(t: T<'a>, n: N) -> Option<&'a str> {
    let l = t.child(t.child(n, is_container)?, is_simple_name)?;
    Some(unquote(t.text(t.find(l, K::IDENTIFIER).unwrap_or(l))))
}
fn empty_call_parentheses(t: T, out: &mut Out) {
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
        out.push(e(t.start(a), t.start(l), " "));
    }
}
fn constructor_start(t: T, c: N) -> Option<usize> {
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
fn constructor_keyword(t: T, out: &mut Out) {
    for c in t.scan([K::PRIMARY_CONSTRUCTOR]) {
        let Some(p) = t.param_list(c) else { continue };
        if !t.has(c, K::CONSTRUCTOR_KEYWORD)
            || t.modifiers(c).is_some()
            || t.comments_in(c).any(|x| x < p)
        {
            continue;
        }
        if let Some(s) = constructor_start(t, c) {
            out.push(e(s, t.start(p), ""))
        }
    }
}
fn empty_primary_constructor(t: T, out: &mut Out) {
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
            out.push(e(s, t.end(c), ""))
        }
    }
}
fn redundant_return(t: T, out: &mut Out) {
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
        out.push(e(t.start(r), t.end(term.unwrap_or(r)), ""));
    }
}
fn implicit_name(s: &str) -> bool {
    matches!(
        s,
        "assign"
            | "compareTo"
            | "contains"
            | "dec"
            | "div"
            | "divAssign"
            | "equals"
            | "get"
            | "getValue"
            | "hasNext"
            | "inc"
            | "invoke"
            | "iterator"
            | "minus"
            | "minusAssign"
            | "next"
            | "not"
            | "of"
            | "plus"
            | "plusAssign"
            | "provideDelegate"
            | "rangeTo"
            | "rangeUntil"
            | "rem"
            | "remAssign"
            | "set"
            | "setValue"
            | "times"
            | "timesAssign"
            | "unaryMinus"
            | "unaryPlus"
    ) || s
        .strip_prefix("component")
        .is_some_and(|d| !d.is_empty() && d.bytes().all(|b| b.is_ascii_digit()))
}
fn unused_imports(t: T, out: &mut Out) {
    let Some(l) = t.import_list() else { return };
    let imports: Vec<N> = t.of(l, K::IMPORT_DIRECTIVE).collect();
    if imports.is_empty() || t.any_comment(l) {
        return;
    }
    let names: Vec<Option<(&str, Option<&str>)>> = imports
        .iter()
        .map(|&i| {
            if t.has(i, K::MUL) {
                return None;
            }
            let o = t.expr(i).and_then(|r| t.last_name(r))?;
            let a = t.import_alias(i);
            (!implicit_name(o) && !a.is_some_and(implicit_name)).then_some((o, a))
        })
        .collect();
    let cand: HashSet<&str> = names
        .iter()
        .flatten()
        .flat_map(|n| std::iter::once(n.0).chain(n.1))
        .collect();
    if cand.is_empty() {
        return;
    }
    let lens = cand.iter().fold(0u64, |m, c| m | 1 << c.len().min(63));
    let mut used: HashSet<&str> = HashSet::new();
    let header = t.all(l);
    let package = t.find(0, K::PACKAGE_DIRECTIVE).map_or(0..0, |p| t.all(p));
    for i in t.t.find_kinds(0, [], [K::IDENTIFIER]) {
        if header.contains(&i) || package.contains(&i) {
            continue;
        }
        let s = unquote(t.text(i));
        if lens & 1 << s.len().min(63) != 0 && cand.contains(s) {
            used.insert(s);
            if used.len() == cand.len() {
                return;
            }
        }
    }
    let unused = |used: &HashSet<&str>| -> Vec<bool> {
        names
            .iter()
            .map(|n| {
                n.is_some_and(|(o, a)| !used.contains(o) && !a.is_some_and(|a| used.contains(a)))
            })
            .collect()
    };
    let mut u = unused(&used);
    if !u.contains(&true) {
        return;
    }
    for d in t.t.find_kinds(0, [], [K::DOC_COMMENT]) {
        let s = t.text(d);
        for w in s.split(|c: char| !(c.is_alphanumeric() || c == '_')) {
            if cand.contains(w) {
                used.insert(w);
            }
        }
        for w in s.split('\n') {
            for q in w.split('`') {
                if cand.contains(q) {
                    used.insert(q);
                }
            }
        }
    }
    u = unused(&used);
    let last = imports.len() - 1;
    let mut i = 0;
    while i <= last {
        if !u[i] {
            i += 1;
            continue;
        }
        let first = i;
        while i <= last && u[i] {
            i += 1
        }
        let z = i - 1;
        out.push(e(
            if z == last && first > 0 {
                t.end(imports[first - 1])
            } else {
                t.start(imports[first])
            },
            if z == last {
                t.end(imports[last])
            } else {
                t.start(imports[z + 1])
            },
            "",
        ));
    }
}
fn no_labels(t: T, edge: &[N]) -> bool {
    !edge
        .iter()
        .any(|&x| matches!(t.kind(x), K::ANNOTATED_EXPRESSION | K::LABELED_EXPRESSION))
}
fn negated_operators(t: T, out: &mut Out) {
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
        out.push(e(
            t.start(p),
            t.start(x),
            word_sep(t.char_before(t.start(p))),
        ));
        out.push(e(
            t.start(op),
            t.end(op),
            format!(
                "{}{neg}{}",
                sp(t.char_before(t.start(op))),
                sp(t.char_at(t.end(op)))
            ),
        ));
        out.push(e(t.end(x), t.end(p), word_sep(t.char_at(t.end(p)))));
        for b in t.breaks_to_spaces(x, just_braces) {
            if !breaks.contains(&b) {
                breaks.push(b)
            }
        }
    }
    breaks.retain(|s| !out.iter().any(|x| x.start < s.end && s.start < x.end));
    out.extend(breaks);
}
fn is_value_of(t: T, p: N, n: N) -> bool {
    match t.kind(p) {
        K::PROPERTY | K::DESTRUCTURING_DECLARATION => t.after_eq(p) == Some(n),
        K::FUNCTION_LITERAL => false,
        k if with_body(k) => t.body_expr(p) == Some(n),
        _ => false,
    }
}
fn negation_position(t: T, n: N) -> bool {
    let Some(p) = t.parent(n) else { return false };
    match t.kind(p) {
        K::BINARY_EXPRESSION => match t.op_token(p) {
            K::ANDAND | K::OROR => true,
            k if is_assign_op(k) => t.right(p) == Some(n),
            _ => false,
        },
        k if is_body_container(k) => t.pk(p) == Some(K::IF),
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
fn null_comparison(t: T, out: &mut Out) {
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
        out.push(e(
            t.start(c),
            t.start(o),
            word_sep(t.char_before(t.start(c))),
        ));
        out.push(e(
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

fn unwrappable_if(t: T, b: N) -> Option<N> {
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
fn dangles(t: T, n: N) -> bool {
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
fn exhaustive(t: T, i: N) -> bool {
    let Some(b) = t.expr_under(i, K::ELSE).and_then(|b| unlabeled(t, b)) else {
        return false;
    };
    match t.kind(b) {
        K::IF => exhaustive(t, b),
        K::BLOCK => unwrappable_if(t, b).is_none_or(|x| exhaustive(t, x)),
        _ => true,
    }
}
fn implicit_result(t: T, n: N) -> bool {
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
fn else_braces(t: T, out: &mut Out) {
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
        out.push(e(
            t.start(b),
            t.start(i),
            word_sep(t.char_before(t.start(b))),
        ));
        out.push(e(t.end(i), t.end(b), word_sep(t.char_at(t.end(b)))));
    }
}

#[derive(PartialEq, Clone, Copy)]
enum Pos {
    Delimited,
    Value,
    WhenCondition,
    Statement,
}
fn left_edge(t: T, n: N) -> Vec<N> {
    std::iter::successors(Some(n), |&x| t.kids(x).find(|&c| !t.trivia(c))).collect()
}
fn right_edge(t: T, n: N) -> Vec<N> {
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
fn redundant_parentheses(t: T, out: &mut Out) {
    let mut exposed: HashSet<N> = HashSet::new();
    for o in t.scan([K::PARENTHESIZED]) {
        if t.pk(o) == Some(K::PARENTHESIZED)
            || (!exposed.is_empty() && t.t.last_child(o).is_some_and(|l| exposed.contains(&l)))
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
            exposed.extend(t.unnested(c, all_brackets));
            out.push(e(
                t.start(o),
                t.start(c),
                word_sep(t.char_before(t.start(o))),
            ));
            out.push(e(t.end(c), t.end(o), word_sep(t.char_at(t.end(o)))));
            out.extend(t.breaks_to_spaces(c, all_brackets));
        } else if let Some(s) = second
            && !commented(s)
        {
            out.push(e(t.start(s), t.start(c), ""));
            out.push(e(t.end(c), t.end(s), ""))
        }
    }
}
fn paren_position(t: T, n: N) -> Option<Pos> {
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
fn redundant_paren(t: T, o: N, c: N, commented: bool) -> bool {
    let Some(pos) = paren_position(t, o) else {
        return false;
    };
    if commented || t.is_infix_chain(Some(c)) {
        return false;
    }
    let edge = left_edge(t, c);
    if !no_labels(t, &edge)
        || t.is_assignment(c)
        || t.unnested(c, all_brackets).iter().any(|&x| t.is_cmt(x))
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
fn exposes_type_arguments(t: T, o: N, c: N) -> bool {
    let has = |k: K| {
        t.all(c)
            .any(|x| t.kind(x) == k && t.pk(x) == Some(K::OPERATION_REFERENCE))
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
fn closes_before(t: T, c: N, o: N) -> bool {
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
                .any(|x| unlabeled(t, x).is_some_and(|x| t.kind(x) == K::LAMBDA_EXPRESSION)))
            && any(&|x| t.kind(x) == K::CALL_EXPRESSION))
        && !(t.kind(after) == K::ARROW
            && any(&|x| t.kind(x) == K::TYPE_REFERENCE && t.clashes_with_arrow(x)))
}
fn unwrapped(t: T, n: N) -> Option<N> {
    match t.kind(n) {
        K::SCRIPT_INITIALIZER | K::PARENTHESIZED => unwrapped(t, t.expr(n)?),
        _ => Some(n),
    }
}
fn sibling(t: T, n: N, forward: bool) -> Option<N> {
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
fn starts_statement(t: T, o: N, c: N, edge: &[N], previous: Option<N>, next: Option<N>) -> bool {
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
fn open_result(t: T, n: Option<N>) -> bool {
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

fn same_type(t: T, a: Option<N>, b: Option<N>) -> bool {
    matches!((a, b), (Some(a), Some(b)) if collapse(t.text(a)) == collapse(t.text(b)))
}
fn setter_parameter(t: T, a: N) -> Option<N> {
    t.find(t.param_list(a)?, K::VALUE_PARAMETER)
}
fn redundant_parameter_type(t: T, a: N) -> bool {
    let Some(ty) = setter_parameter(t, a).and_then(|p| t.find(p, K::TYPE_REFERENCE)) else {
        return true;
    };
    let p = t.parent(a).unwrap();
    let pt = t
        .type_after_colon(p)
        .or_else(|| t.getter(p).and_then(|g| t.find(g, K::TYPE_REFERENCE)));
    let ann = |x: N| {
        t.t.find_kinds(x, [K::ANNOTATION_ENTRY, K::FUNCTION_TYPE], [])
            .next()
            .is_some()
    };
    same_type(t, Some(ty), pt) || (!ann(ty) && !pt.is_some_and(ann))
}
fn accessor_type(t: T, out: &mut Out) {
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
            out.push(e(s, z, ""))
        }
    }
}
fn bodyless(t: T, a: N) -> bool {
    t.expr(a).is_none() && t.param_list(a).is_none() && !t.has(a, K::TYPE_REFERENCE)
}
fn is_field(t: T, n: Option<N>) -> bool {
    n.is_some_and(|n| t.kind(n) == K::REFERENCE_EXPRESSION && t.text(n) == "field")
}
fn restates_default(t: T, a: N) -> bool {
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
fn redundant_accessor(t: T, out: &mut Out) {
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
                    Some(n) => e(t.end(placeholder(a)), t.start(n), "\n"),
                    None => e(t.end(placeholder(a)), t.end(t.expr(a).unwrap_or(a)), ""),
                }
            } else if let Some(n) = live {
                e(t.start(a), t.start(n), "")
            } else {
                let code = |&x: &N| t.is_code(x) && t.kind(x) != K::SEMICOLON;
                let last = t
                    .all(a)
                    .rev()
                    .find(|x| t.t.is_token(*x) && code(x))
                    .unwrap();
                e(
                    t.end(t.leaves_before(a).find(code).unwrap()),
                    t.end(last),
                    "",
                )
            });
        }
    }
}
fn accessor_removable(t: T, p: N, a: N, acc: &[N], whole: bool) -> bool {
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
    if (t.property_local(p) && t.pk(pp) != Some(K::SCRIPT))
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
            || t.has(a, K::CONTRACT_EFFECT_LIST)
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
fn any_bound(t: T, out: &mut Out) {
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
            .then(|| e(s, z, rep))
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
fn empty_annotation_parentheses(t: T, out: &mut Out) {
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
                        && t.pk(p) == Some(K::FUNCTION_TYPE)
                        && t.first(p) == Some(n)
                })
            };
            if matches!(k, K::LT | K::DOT | K::SAFE_ACCESS | K::EXCL)
                || (k == K::LPAR && !function())
            {
                continue;
            }
        }
        out.push(e(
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
fn number_case(t: T, out: &mut Out) {
    for n in
        t.t.find_kinds(0, [], [K::INTEGER_LITERAL, K::FLOAT_LITERAL])
    {
        let s = t.text(n);
        if !s
            .bytes()
            .any(|b| matches!(b, b'X' | b'B' | b'U' | b'E' | b'F'))
        {
            continue;
        }
        let r = if t.kind(n) == K::FLOAT_LITERAL {
            s.replace('E', "e").replace('F', "f")
        } else {
            let hex = matches!(s.get(..2), Some("0x" | "0X"));
            let bin = !hex && matches!(s.get(..2), Some("0b" | "0B"));
            let (p, rest) = if hex || bin { s.split_at(2) } else { ("", s) };
            let d = rest.strip_suffix('L').unwrap_or(rest);
            let d = d.strip_suffix(['u', 'U']).unwrap_or(d);
            let suffix = &rest[d.len()..];
            let b = d.as_bytes();
            let ok = !b.is_empty()
                && b[0] != b'_'
                && b[b.len() - 1] != b'_'
                && b.iter().all(|&c| {
                    c == b'_'
                        || if hex {
                            c.is_ascii_hexdigit()
                        } else if bin {
                            c == b'0' || c == b'1'
                        } else {
                            c.is_ascii_digit()
                        }
                });
            if !ok {
                continue;
            }
            format!("{}{d}{}", p.to_lowercase(), suffix.replace('U', "u"))
        };
        if r != s {
            out.push(e(t.start(n), t.end(n), r))
        }
    }
}
pub fn redundant_public(t: T, out: &mut Vec<Edit>) {
    use K::*;
    let nonpublic = |x| {
        [PRIVATE_KEYWORD, PROTECTED_KEYWORD, INTERNAL_KEYWORD]
            .into_iter()
            .any(|k| t.has_modifier(x, k))
    };
    let member = |x| {
        t.parent(x)
            .is_some_and(|p| p == 0 || t.kind(p) == CLASS_BODY || t.pk(p) == Some(SCRIPT))
    };
    for m in t.scan([MODIFIER_LIST]) {
        let Some(keyword) = t.find(m, PUBLIC_KEYWORD) else {
            continue;
        };
        let owner = t.parent(m).unwrap();
        if nonpublic(owner) || t.has(m, OVERRIDE_KEYWORD) || t.of(m, PUBLIC_KEYWORD).count() != 1 {
            continue;
        }
        let kind = t.kind(owner);
        let allowed = match kind {
            CLASS | OBJECT_DECLARATION | FUN | PROPERTY | TYPEALIAS => member(owner),
            PRIMARY_CONSTRUCTOR | SECONDARY_CONSTRUCTOR => t
                .ancestors(owner)
                .find(|&n| is_class_or_object(t.kind(n)))
                .is_some_and(|n| {
                    t.kind(n) == CLASS
                        && !t.has_modifier(n, ENUM_KEYWORD)
                        && !t.has_modifier(n, SEALED_KEYWORD)
                }),
            VALUE_PARAMETER => {
                t.parent(owner)
                    .is_some_and(|p| t.pk(p) == Some(PRIMARY_CONSTRUCTOR))
                    && (t.has(owner, VAL_KEYWORD) || t.has(owner, VAR_KEYWORD))
            }
            PROPERTY_ACCESSOR => {
                let p = t.parent(owner).unwrap();
                member(p)
                    && !nonpublic(p)
                    && (!t.has_modifier(p, OVERRIDE_KEYWORD) || t.has_modifier(p, PUBLIC_KEYWORD))
            }
            _ => false,
        };
        if !allowed {
            continue;
        }
        let Some(next) = t
            .leaves_after(keyword)
            .find(|&x| !is_ws(t.kind(x)) && !t.empty(x))
        else {
            continue;
        };
        if kind == PROPERTY_ACCESSOR
            && bodyless(t, owner)
            && t.sig(m).count() == 1
            && !t.is_cmt(next)
        {
            let p = t.parent(owner).unwrap();
            if !accessor_removable(t, p, owner, &t.accessors(p), true) {
                continue;
            }
            let start = t
                .leaves_before(owner)
                .find(|&x| !is_ws(t.kind(x)))
                .map_or(t.start(owner), |x| t.end(x));
            out.push(e(start, t.end(owner), ""));
            continue;
        }
        if !t.is_cmt(next) {
            out.push(e(t.start(keyword), t.start(next), ""));
            continue;
        }
        let prev = t
            .leaves_before(keyword)
            .find(|&x| !is_ws(t.kind(x)) && !t.empty(x));
        let start = prev.map_or(0, |x| t.end(x));
        let sep = match prev {
            None => "",
            Some(n) if t.is_cmt(n) => &t.src[start..t.start(keyword)],
            _ if kind == PRIMARY_CONSTRUCTOR && t.kind(next) == EOL_COMMENT => continue,
            _ if kind == VALUE_PARAMETER && t.kind(next) == EOL_COMMENT => "\n",
            _ if matches!(kind, PRIMARY_CONSTRUCTOR | VALUE_PARAMETER) => " ",
            _ if t.src[start..t.start(keyword)].matches('\n').count() > 1 => "\n\n",
            _ => "\n",
        };
        out.push(e(start, t.start(next), sep))
    }
}
