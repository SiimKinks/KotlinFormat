pub use crate::syntax::{K, Tree};
use crate::text::{has_nl, unquote, ws_char};
pub type N = u32;

#[derive(Clone, Copy)]
pub struct Syntax<'a> {
    pub tree: &'a Tree,
    pub src: &'a str,
    pub script: bool,
}

pub struct Kids<'a> {
    syntax: Syntax<'a>,
    next: N,
    end: N,
}
impl Iterator for Kids<'_> {
    type Item = N;
    #[inline]
    fn next(&mut self) -> Option<N> {
        let c = self.next;
        if c >= self.end {
            return None;
        }
        self.next = self.syntax.tree.subtree_end(c);
        Some(c)
    }
}

#[inline]
pub fn is_comment(k: K) -> bool {
    matches!(
        k,
        K::EOL_COMMENT | K::BLOCK_COMMENT | K::SHEBANG_COMMENT | K::DOC_COMMENT
    )
}
#[inline]
pub fn is_ws(k: K) -> bool {
    k == K::WHITE_SPACE
}
pub fn is_qualified(k: K) -> bool {
    matches!(k, K::DOT_QUALIFIED_EXPRESSION | K::SAFE_ACCESS_EXPRESSION)
}
pub fn is_unary(k: K) -> bool {
    matches!(k, K::PREFIX_EXPRESSION | K::POSTFIX_EXPRESSION)
}
pub fn is_loop(k: K) -> bool {
    matches!(k, K::FOR | K::WHILE | K::DO_WHILE)
}
pub fn is_constant(k: K) -> bool {
    matches!(
        k,
        K::NULL
            | K::BOOLEAN_CONSTANT
            | K::FLOAT_CONSTANT
            | K::CHARACTER_CONSTANT
            | K::INTEGER_CONSTANT
    )
}
pub fn is_class(k: K) -> bool {
    matches!(k, K::CLASS | K::ENUM_ENTRY)
}
pub fn is_class_or_object(k: K) -> bool {
    matches!(k, K::CLASS | K::ENUM_ENTRY | K::OBJECT_DECLARATION)
}
pub fn is_container(k: K) -> bool {
    matches!(
        k,
        K::CONDITION
            | K::LOOP_RANGE
            | K::LABEL_QUALIFIER
            | K::INDICES
            | K::THEN
            | K::ELSE
            | K::BODY
    )
}
pub fn is_type_element(k: K) -> bool {
    matches!(
        k,
        K::USER_TYPE
            | K::DYNAMIC_TYPE
            | K::FUNCTION_TYPE
            | K::NULLABLE_TYPE
            | K::INTERSECTION_TYPE
            | K::UNION_TYPE
    )
}
pub fn is_super_entry(k: K) -> bool {
    matches!(
        k,
        K::DELEGATED_SUPER_TYPE_ENTRY | K::SUPER_TYPE_CALL_ENTRY | K::SUPER_TYPE_ENTRY
    )
}
pub fn is_argument(k: K) -> bool {
    matches!(k, K::VALUE_ARGUMENT | K::LAMBDA_ARGUMENT)
}
pub fn is_when_condition(k: K) -> bool {
    matches!(
        k,
        K::WHEN_CONDITION_EXPRESSION | K::WHEN_CONDITION_IN_RANGE | K::WHEN_CONDITION_IS_PATTERN
    )
}
pub fn is_assign_op(k: K) -> bool {
    matches!(
        k,
        K::EQ | K::PLUSEQ | K::MINUSEQ | K::MULTEQ | K::DIVEQ | K::PERCEQ
    )
}
pub fn is_simple_name(k: K) -> bool {
    matches!(
        k,
        K::REFERENCE_EXPRESSION
            | K::ENUM_ENTRY_SUPERCLASS_REFERENCE_EXPRESSION
            | K::OPERATION_REFERENCE
            | K::LABEL
    )
}
pub fn is_decl(k: K) -> bool {
    matches!(
        k,
        K::CLASS
            | K::FUN
            | K::PROPERTY
            | K::DESTRUCTURING_DECLARATION
            | K::DESTRUCTURING_DECLARATION_ENTRY
            | K::OBJECT_DECLARATION
            | K::COMPANION_BLOCK
            | K::TYPEALIAS
            | K::ENUM_ENTRY
            | K::CLASS_INITIALIZER
            | K::SCRIPT_INITIALIZER
            | K::SECONDARY_CONSTRUCTOR
            | K::PRIMARY_CONSTRUCTOR
            | K::TYPE_PARAMETER
            | K::VALUE_PARAMETER
            | K::PROPERTY_ACCESSOR
            | K::BACKING_FIELD
            | K::SCRIPT
            | K::FUNCTION_LITERAL
    )
}
pub fn is_expr(k: K) -> bool {
    is_decl(k)
        || is_constant(k)
        || is_simple_name(k)
        || is_qualified(k)
        || is_unary(k)
        || is_loop(k)
        || matches!(
            k,
            K::CONSTRUCTOR_CALLEE
                | K::CONSTRUCTOR_DELEGATION_REFERENCE
                | K::STRING_TEMPLATE
                | K::PARENTHESIZED
                | K::RETURN
                | K::THROW
                | K::CONTINUE
                | K::BREAK
                | K::IF
                | K::TRY
                | K::BLOCK
                | K::LAMBDA_EXPRESSION
                | K::ANNOTATED_EXPRESSION
                | K::THIS_EXPRESSION
                | K::SUPER_EXPRESSION
                | K::BINARY_EXPRESSION
                | K::BINARY_WITH_TYPE
                | K::IS_EXPRESSION
                | K::LABELED_EXPRESSION
                | K::CALL_EXPRESSION
                | K::ARRAY_ACCESS_EXPRESSION
                | K::CALLABLE_REFERENCE_EXPRESSION
                | K::CLASS_LITERAL_EXPRESSION
                | K::OBJECT_LITERAL
                | K::WHEN
                | K::COLLECTION_LITERAL_EXPRESSION
        )
}
pub fn is_keyword(k: K) -> bool {
    matches!(
        k,
        K::ERROR_KEYWORD
            | K::ABSTRACT_KEYWORD
            | K::ACTUAL_KEYWORD
            | K::ALL_KEYWORD
            | K::ANNOTATION_KEYWORD
            | K::AS_KEYWORD
            | K::AS_SAFE
            | K::BREAK_KEYWORD
            | K::BY_KEYWORD
            | K::CATCH_KEYWORD
            | K::CLASS_KEYWORD
            | K::COMPANION_KEYWORD
            | K::CONSTRUCTOR_KEYWORD
            | K::CONST_KEYWORD
            | K::CONTEXT_KEYWORD
            | K::CONTINUE_KEYWORD
            | K::CONTRACT_KEYWORD
            | K::CROSSINLINE_KEYWORD
            | K::DATA_KEYWORD
            | K::DELEGATE_KEYWORD
            | K::DO_KEYWORD
            | K::DYNAMIC_KEYWORD
            | K::ELSE_KEYWORD
            | K::ENUM_KEYWORD
            | K::EXPECT_KEYWORD
            | K::EXTERNAL_KEYWORD
            | K::FALSE_KEYWORD
            | K::FIELD_KEYWORD
            | K::FILE_KEYWORD
            | K::FINALLY_KEYWORD
            | K::FINAL_KEYWORD
            | K::FOR_KEYWORD
            | K::FUN_KEYWORD
            | K::GET_KEYWORD
            | K::IF_KEYWORD
            | K::IMPORT_KEYWORD
            | K::INFIX_KEYWORD
            | K::INIT_KEYWORD
            | K::INLINE_KEYWORD
            | K::INNER_KEYWORD
            | K::INTERFACE_KEYWORD
            | K::INTERNAL_KEYWORD
            | K::IN_KEYWORD
            | K::IS_KEYWORD
            | K::LATEINIT_KEYWORD
            | K::NOINLINE_KEYWORD
            | K::NOT_IN
            | K::NOT_IS
            | K::NULL_KEYWORD
            | K::OBJECT_KEYWORD
            | K::OPEN_KEYWORD
            | K::OPERATOR_KEYWORD
            | K::OUT_KEYWORD
            | K::OVERRIDE_KEYWORD
            | K::PACKAGE_KEYWORD
            | K::PARAM_KEYWORD
            | K::PRIVATE_KEYWORD
            | K::PROPERTY_KEYWORD
            | K::PROTECTED_KEYWORD
            | K::PUBLIC_KEYWORD
            | K::RECEIVER_KEYWORD
            | K::REIFIED_KEYWORD
            | K::RETURN_KEYWORD
            | K::SEALED_KEYWORD
            | K::SETPARAM_KEYWORD
            | K::SET_KEYWORD
            | K::SUPER_KEYWORD
            | K::SUSPEND_KEYWORD
            | K::TAILREC_KEYWORD
            | K::THIS_KEYWORD
            | K::THROW_KEYWORD
            | K::TRUE_KEYWORD
            | K::TRY_KEYWORD
            | K::TYPEOF_KEYWORD
            | K::TYPE_ALIAS_KEYWORD
            | K::VALUE_KEYWORD
            | K::VAL_KEYWORD
            | K::VARARG_KEYWORD
            | K::VAR_KEYWORD
            | K::WHEN_KEYWORD
            | K::WHERE_KEYWORD
            | K::WHILE_KEYWORD
    )
}
pub fn is_modifier(k: K) -> bool {
    matches!(
        k,
        K::ERROR_KEYWORD
            | K::ABSTRACT_KEYWORD
            | K::ENUM_KEYWORD
            | K::OPEN_KEYWORD
            | K::INNER_KEYWORD
            | K::OVERRIDE_KEYWORD
            | K::PRIVATE_KEYWORD
            | K::PUBLIC_KEYWORD
            | K::INTERNAL_KEYWORD
            | K::PROTECTED_KEYWORD
            | K::OUT_KEYWORD
            | K::IN_KEYWORD
            | K::VARARG_KEYWORD
            | K::REIFIED_KEYWORD
            | K::COMPANION_KEYWORD
            | K::SEALED_KEYWORD
            | K::FINAL_KEYWORD
            | K::LATEINIT_KEYWORD
            | K::DATA_KEYWORD
            | K::VALUE_KEYWORD
            | K::INLINE_KEYWORD
            | K::NOINLINE_KEYWORD
            | K::TAILREC_KEYWORD
            | K::EXTERNAL_KEYWORD
            | K::ANNOTATION_KEYWORD
            | K::CROSSINLINE_KEYWORD
            | K::CONST_KEYWORD
            | K::OPERATOR_KEYWORD
            | K::INFIX_KEYWORD
            | K::SUSPEND_KEYWORD
            | K::EXPECT_KEYWORD
            | K::ACTUAL_KEYWORD
            | K::FUN_KEYWORD
    )
}

pub const MULTIPLICATIVE: i32 = 1;
pub const ADDITIVE: i32 = 2;
pub const RANGE: i32 = 3;
pub const INFIX: i32 = 4;
pub const MEMBERSHIP: i32 = 5;
pub const COMPARISON: i32 = 6;
pub const EQUALITY: i32 = 7;

impl<'a> Syntax<'a> {
    pub fn new(tree: &'a Tree, script: bool) -> Self {
        Syntax {
            tree,
            src: tree.text(),
            script,
        }
    }
    #[inline]
    pub fn kind(self, n: N) -> K {
        self.tree.kind(n)
    }
    #[inline]
    pub fn is(self, n: Option<N>, k: K) -> bool {
        n.is_some_and(|n| self.kind(n) == k)
    }
    #[inline]
    pub fn parent(self, n: N) -> Option<N> {
        self.tree.parent(n)
    }
    pub fn parent_kind(self, n: N) -> Option<K> {
        self.parent(n).map(|p| self.kind(p))
    }
    #[inline]
    pub fn first(self, n: N) -> Option<N> {
        self.tree.first_child(n)
    }
    #[inline]
    pub fn next(self, n: N) -> Option<N> {
        self.tree.next_sibling(n)
    }
    #[inline]
    pub fn prev(self, n: N) -> Option<N> {
        self.tree.prev_sibling(n)
    }
    pub fn start(self, n: N) -> usize {
        self.tree.text_range(n).start() as usize
    }
    pub fn end(self, n: N) -> usize {
        self.tree.text_range(n).end() as usize
    }
    #[inline]
    pub fn text(self, n: N) -> &'a str {
        let r = self.tree.text_range(n);
        &self.src[r.start() as usize..r.end() as usize]
    }
    #[inline]
    pub fn empty(self, n: N) -> bool {
        self.tree.text_range(n).is_empty()
    }
    pub fn kids(self, n: N) -> Kids<'a> {
        Kids {
            syntax: self,
            next: n + 1,
            end: self.tree.subtree_end(n),
        }
    }
    pub fn sig(self, n: N) -> impl Iterator<Item = N> + 'a {
        self.kids(n)
            .filter(move |&c| !is_ws(self.kind(c)) && !self.empty(c))
    }
    pub fn all(self, n: N) -> std::ops::Range<N> {
        n..self.tree.subtree_end(n)
    }
    pub fn find(self, n: N, k: K) -> Option<N> {
        self.kids(n).find(|&c| self.kind(c) == k)
    }
    pub fn has(self, n: N, k: K) -> bool {
        self.find(n, k).is_some()
    }
    pub fn child(self, n: N, p: fn(K) -> bool) -> Option<N> {
        self.kids(n).find(|&c| p(self.kind(c)))
    }
    pub fn of(self, n: N, k: K) -> impl Iterator<Item = N> + 'a {
        self.kids(n).filter(move |&c| self.kind(c) == k)
    }
    pub fn next_expr(self, n: N) -> Option<N> {
        let mut s = self.next(n);
        while let Some(x) = s {
            if is_expr(self.kind(x)) {
                return s;
            }
            s = self.next(x)
        }
        None
    }
    pub fn prev_expr(self, n: N) -> Option<N> {
        let mut s = self.prev(n);
        while let Some(x) = s {
            if is_expr(self.kind(x)) {
                return s;
            }
            s = self.prev(x)
        }
        None
    }
    pub fn next_leaf(self, n: N) -> Option<N> {
        (self.tree.subtree_end(n)..self.tree.len() as N).find(|&i| self.tree.is_token(i))
    }
    pub fn prev_leaf(self, n: N) -> Option<N> {
        (0..n).rev().find(|&i| self.tree.is_token(i))
    }
    pub fn ancestors(self, n: N) -> impl Iterator<Item = N> + 'a {
        std::iter::successors(self.parent(n), move |&p| self.parent(p))
    }

    pub fn expr(self, n: N) -> Option<N> {
        self.child(n, is_expr)
    }
    pub fn unlabeled(self, n: N) -> Option<N> {
        if matches!(
            self.kind(n),
            K::ANNOTATED_EXPRESSION | K::LABELED_EXPRESSION
        ) {
            self.unlabeled(self.expr(n)?)
        } else {
            Some(n)
        }
    }
    pub fn expr_under(self, n: N, k: K) -> Option<N> {
        self.expr(self.find(n, k)?)
    }
    pub fn op_ref(self, n: N) -> N {
        self.find(n, K::OPERATION_REFERENCE)
            .expect("operation reference")
    }
    pub fn op_token(self, n: N) -> K {
        let r = self.op_ref(n);
        self.first(r)
            .map_or(K::OPERATION_REFERENCE, |c| self.kind(c))
    }
    pub fn bin_op(self, n: N) -> Option<K> {
        (self.kind(n) == K::BINARY_EXPRESSION).then(|| self.op_token(n))
    }
    pub fn left(self, n: N) -> Option<N> {
        self.prev_expr(self.op_ref(n))
    }
    pub fn right(self, n: N) -> Option<N> {
        self.next_expr(self.op_ref(n))
    }
    pub fn unary_base(self, n: N) -> Option<N> {
        if self.kind(n) == K::PREFIX_EXPRESSION {
            self.next_expr(self.op_ref(n))
        } else {
            self.expr(n)
        }
    }
    fn q_op(self, n: N) -> Option<N> {
        self.child(n, |k| {
            matches!(k, K::DOT | K::SAFE_ACCESS | K::ERROR_SAFE_ACCESS)
        })
    }
    pub fn receiver(self, n: N) -> N {
        self.prev_expr(self.q_op(n).unwrap()).expect("receiver")
    }
    pub fn selector(self, n: N) -> Option<N> {
        self.next_expr(self.q_op(n)?)
    }
    pub fn callee(self, n: N) -> Option<N> {
        self.find(n, K::REFERENCE_EXPRESSION)
            .or_else(|| self.expr(n))
    }
    pub fn arg_list(self, n: N) -> Option<N> {
        self.find(n, K::VALUE_ARGUMENT_LIST)
    }
    pub fn values(self, call: N) -> impl Iterator<Item = N> + 'a {
        self.arg_list(call)
            .into_iter()
            .flat_map(move |l| self.of(l, K::VALUE_ARGUMENT))
    }
    pub fn lambda_args(self, call: N) -> impl Iterator<Item = N> + 'a {
        self.of(call, K::LAMBDA_ARGUMENT)
    }
    pub fn is_named(self, arg: N) -> bool {
        self.has(arg, K::VALUE_ARGUMENT_NAME)
    }
    pub fn type_after_colon(self, n: N) -> Option<N> {
        let mut x = self.find(n, K::COLON);
        while let Some(y) = x {
            if self.kind(y) == K::TYPE_REFERENCE {
                return x;
            }
            x = self.next(y)
        }
        None
    }
    pub fn param_list(self, n: N) -> Option<N> {
        self.find(n, K::VALUE_PARAMETER_LIST)
    }
    pub fn has_params(self, list: N) -> bool {
        self.has(list, K::VALUE_PARAMETER)
    }
    pub fn sealed_types_of(self, params: N) -> Vec<N> {
        self.parent(params)
            .filter(|&c| self.kind(c) == K::PRIMARY_CONSTRUCTOR)
            .and_then(|c| self.parent(c))
            .and_then(|class| self.find(class, K::SUPER_TYPE_LIST))
            .into_iter()
            .flat_map(|list| self.kids(list))
            .filter_map(|entry| {
                let callee = self.find(entry, K::CONSTRUCTOR_CALLEE).unwrap_or(entry);
                let ty = self.find(callee, K::TYPE_REFERENCE)?;
                self.declared_class(self.find(ty, K::USER_TYPE)?)
            })
            .filter(|&class| self.has_modifier(class, K::SEALED_KEYWORD))
            .collect()
    }
    fn declared_class(self, ty: N) -> Option<N> {
        let name = self.ref_name(self.find(ty, K::REFERENCE_EXPRESSION)?);
        let class_in = |scope: N| {
            self.kids(scope).find(|&c| {
                matches!(self.kind(c), K::CLASS | K::OBJECT_DECLARATION)
                    && self.name(c) == Some(name)
            })
        };
        match self.find(ty, K::USER_TYPE) {
            Some(outer) => class_in(self.find(self.declared_class(outer)?, K::CLASS_BODY)?),
            None => self.ancestors(ty).find_map(class_in),
        }
    }
    pub fn name(self, n: N) -> Option<&'a str> {
        self.find(n, K::IDENTIFIER).map(|i| unquote(self.text(i)))
    }
    pub fn ref_name(self, n: N) -> &'a str {
        let e = self
            .child(n, |k| {
                matches!(k, K::IDENTIFIER | K::THIS_KEYWORD | K::SUPER_KEYWORD)
            })
            .unwrap_or(n);
        unquote(self.text(e))
    }
    pub fn modifiers(self, n: N) -> Option<N> {
        self.find(n, K::MODIFIER_LIST)
    }
    pub fn has_modifier(self, n: N, k: K) -> bool {
        self.modifiers(n).is_some_and(|m| self.has(m, k))
    }
    pub fn after_eq(self, n: N) -> Option<N> {
        self.next_expr(self.find(n, K::EQ)?)
    }
    pub fn literal(self, lambda: N) -> N {
        self.find(lambda, K::FUNCTION_LITERAL)
            .expect("function literal")
    }

    pub fn any_comment(self, n: N) -> bool {
        self.all(n).any(|c| is_comment(self.kind(c)))
    }
    pub fn ws_inside(self, n: N) -> bool {
        (n + 1..self.tree.subtree_end(n)).any(|c| {
            let k = self.kind(c);
            is_ws(k) || is_comment(k)
        })
    }
    pub fn is_nl_ws(self, n: Option<N>) -> bool {
        n.is_some_and(|p| is_ws(self.kind(p)) && has_nl(self.text(p)))
    }
    pub fn nl_before(self, n: N) -> bool {
        self.is_nl_ws(self.prev(n))
    }
    pub fn nl_after(self, n: N) -> bool {
        self.is_nl_ws(self.next(n))
    }
    pub fn is_cmt(self, n: N) -> bool {
        is_comment(self.kind(n))
    }
    pub fn ends_with_line_comment(self, n: N) -> bool {
        self.kind(self.tree.subtree_end(n) - 1) == K::EOL_COMMENT
    }
    pub fn starts_line(self, n: N) -> bool {
        let before = &self.src[..self.start(n)];
        let trimmed = before.trim_end_matches(ws_char);
        before.is_empty() || has_nl(&before[trimmed.len()..])
    }
    pub fn next_code(self, n: N) -> Option<N> {
        let mut s = self.next(n);
        while let Some(x) = s {
            let k = self.kind(x);
            if !is_ws(k) && !is_comment(k) {
                break;
            }
            s = self.next(x)
        }
        s
    }
    pub fn next_sig(self, n: N) -> Option<N> {
        let mut s = self.next(n);
        while let Some(x) = s {
            if !is_ws(self.kind(x)) && !self.empty(x) {
                break;
            }
            s = self.next(x)
        }
        s
    }
    pub fn prev_sig(self, n: N) -> Option<N> {
        let mut s = self.prev(n);
        while let Some(x) = s {
            if !is_ws(self.kind(x)) && !self.empty(x) {
                break;
            }
            s = self.prev(x)
        }
        s
    }
    pub fn first_sig(self, n: N) -> N {
        self.sig(n).next().expect("child")
    }
    pub fn is_elvis(self, n: N) -> bool {
        self.bin_op(n) == Some(K::ELVIS)
    }
    pub fn is_assignment(self, n: N) -> bool {
        self.bin_op(n).is_some_and(is_assign_op)
    }
    pub fn is_logical(self, n: N) -> bool {
        matches!(self.bin_op(n), Some(K::ANDAND | K::OROR))
    }
    pub fn precedence(self, n: N) -> Option<i32> {
        Some(match self.bin_op(n)? {
            K::MUL | K::DIV | K::PERC => MULTIPLICATIVE,
            K::PLUS | K::MINUS => ADDITIVE,
            K::RANGE | K::RANGE_UNTIL => RANGE,
            K::IDENTIFIER => INFIX,
            K::IN_KEYWORD | K::NOT_IN => MEMBERSHIP,
            K::LT | K::GT | K::LTEQ | K::GTEQ => COMPARISON,
            K::EQEQ | K::EXCLEQ | K::EQEQEQ | K::EXCLEQEQEQ => EQUALITY,
            _ => return None,
        })
    }
    pub fn is_infix_chain(self, n: Option<N>) -> bool {
        let (mut call, mut calls, mut only_pairs) = (n, 0, true);
        while let Some(c) = call {
            if self.bin_op(c) != Some(K::IDENTIFIER) {
                break;
            }
            calls += 1;
            let r = self.op_ref(c);
            only_pairs = only_pairs && unquote(self.text(self.first(r).unwrap_or(r))) == "to";
            call = self.left(c);
        }
        calls > 1 && !only_pairs
    }
    pub fn is_paren_infix_chain(self, n: N) -> bool {
        self.kind(n) == K::PARENTHESIZED && self.is_infix_chain(self.expr(n))
    }
    pub fn raw_string_trim(self, n: N) -> Option<&'a str> {
        if self.kind(n) != K::STRING_TEMPLATE || !self.text(n).starts_with("\"\"\"") {
            return None;
        }
        let q = self
            .parent(n)
            .filter(|&q| self.kind(q) == K::DOT_QUALIFIED_EXPRESSION)?;
        if self.receiver(q) != n {
            return None;
        }
        let call = self
            .selector(q)
            .filter(|&c| self.kind(c) == K::CALL_EXPRESSION)?;
        let name = self.callee(call).map(|c| self.text(c))?;
        let plain = self.values(call).next().is_none()
            && self.lambda_args(call).next().is_none()
            && !self.has(call, K::TYPE_ARGUMENT_LIST);
        (plain && (name == "trimIndent" || name == "trimMargin")).then_some(name)
    }
    pub fn compact_text(self, n: N) -> String {
        let mut out = String::new();
        let mut after = false;
        self.compact(n, &mut out, &mut after);
        out
    }
    fn compact(self, n: N, out: &mut String, after: &mut bool) {
        if self.first(n).is_some() {
            for c in self.kids(n) {
                self.compact(c, out, after)
            }
            return;
        }
        let k = self.kind(n);
        if is_ws(k) || self.empty(n) {
            return;
        }
        let word = k == K::IDENTIFIER || is_keyword(k);
        if *after && word {
            out.push(' ')
        }
        out.push_str(self.text(n));
        *after = word;
    }
}
