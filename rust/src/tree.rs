pub use crate::syntax::{K, Tree};
use crate::text::{has_nl, unquote, width, ws_char};
pub type N = u32;

#[derive(Clone, Copy)]
pub struct T<'a> {
    pub t: &'a Tree,
    pub src: &'a str,
    pub script: bool,
}

pub struct Kids<'a> {
    t: T<'a>,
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
        self.next = self.t.t.subtree_end(c);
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

impl<'a> T<'a> {
    #[inline]
    pub fn kind(self, n: N) -> K {
        self.t.kind(n)
    }
    #[inline]
    pub fn is(self, n: Option<N>, k: K) -> bool {
        n.is_some_and(|n| self.kind(n) == k)
    }
    #[inline]
    pub fn parent(self, n: N) -> Option<N> {
        self.t.parent(n)
    }
    pub fn pk(self, n: N) -> Option<K> {
        self.parent(n).map(|p| self.kind(p))
    }
    #[inline]
    pub fn first(self, n: N) -> Option<N> {
        self.t.first_child(n)
    }
    #[inline]
    pub fn next(self, n: N) -> Option<N> {
        self.t.next_sibling(n)
    }
    #[inline]
    pub fn prev(self, n: N) -> Option<N> {
        self.t.prev_sibling(n)
    }
    pub fn start(self, n: N) -> usize {
        self.t.text_range(n).start() as usize
    }
    pub fn end(self, n: N) -> usize {
        self.t.text_range(n).end() as usize
    }
    #[inline]
    pub fn text(self, n: N) -> &'a str {
        let r = self.t.text_range(n);
        &self.src[r.start() as usize..r.end() as usize]
    }
    #[inline]
    pub fn empty(self, n: N) -> bool {
        self.t.text_range(n).is_empty()
    }
    pub fn kids(self, n: N) -> Kids<'a> {
        Kids {
            t: self,
            next: n + 1,
            end: self.t.subtree_end(n),
        }
    }
    pub fn sig(self, n: N) -> impl Iterator<Item = N> + 'a {
        self.kids(n)
            .filter(move |&c| !is_ws(self.kind(c)) && !self.empty(c))
    }
    pub fn all(self, n: N) -> std::ops::Range<N> {
        n..self.t.subtree_end(n)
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
        (self.t.subtree_end(n)..self.t.len() as N).find(|&i| self.t.is_token(i))
    }
    pub fn prev_leaf(self, n: N) -> Option<N> {
        (0..n).rev().find(|&i| self.t.is_token(i))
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
    pub fn param_list(self, n: N) -> Option<N> {
        self.find(n, K::VALUE_PARAMETER_LIST)
    }
    pub fn has_params(self, list: N) -> bool {
        self.has(list, K::VALUE_PARAMETER)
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
        (n + 1..self.t.subtree_end(n)).any(|c| {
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
    pub fn inline_comment(self, n: N) -> bool {
        self.leads_item(n) && !self.nl_before(n)
    }
    pub fn leads_item(self, n: N) -> bool {
        self.kind(n) == K::BLOCK_COMMENT && !has_nl(self.text(n)) && !self.nl_after(n)
    }
    pub fn ends_with_line_comment(self, n: N) -> bool {
        self.kind(self.t.subtree_end(n) - 1) == K::EOL_COMMENT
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
    pub fn precedes_accessor(self, n: N) -> bool {
        self.next_code(n)
            .is_some_and(|x| matches!(self.kind(x), K::PROPERTY_ACCESSOR | K::BACKING_FIELD))
    }
    pub fn follows_equals(self, n: N) -> bool {
        if !matches!(
            self.pk(n),
            Some(
                K::FUN
                    | K::PROPERTY
                    | K::PROPERTY_ACCESSOR
                    | K::BACKING_FIELD
                    | K::DESTRUCTURING_DECLARATION
            )
        ) {
            return false;
        }
        let mut p = self.prev(n);
        while let Some(x) = p {
            let k = self.kind(x);
            if !is_ws(k) && !is_comment(k) {
                return k == K::EQ;
            }
            p = self.prev(x)
        }
        false
    }
    pub fn first_sig(self, n: N) -> N {
        self.sig(n).next().expect("child")
    }
    pub fn starts_initializer(self, n: N) -> bool {
        match self.parent(n) {
            Some(p) if self.kind(p) == K::BINARY_EXPRESSION => {
                self.first_sig(p) == n && self.starts_initializer(p)
            }
            _ => self.follows_equals(n),
        }
    }
    pub fn leftmost(self, n: N) -> N {
        if self.kind(n) == K::BINARY_EXPRESSION {
            self.leftmost(self.first_sig(n))
        } else {
            n
        }
    }
    pub fn wrapped_operand(self, n: N) -> Option<N> {
        let k = self.kind(n);
        if !matches!(k, K::BINARY_WITH_TYPE | K::POSTFIX_EXPRESSION) {
            return None;
        }
        let mut it = self.sig(n);
        let (a, b, c, d) = (it.next()?, it.next()?, it.next(), it.next());
        let wraps = if k == K::BINARY_WITH_TYPE {
            c.is_some() && d.is_none() && matches!(self.text(b), "as" | "as?")
        } else {
            c.is_none() && self.text(b) == "!!"
        };
        wraps.then_some(a)
    }
    pub fn unwrapped_body(self, n: N) -> Option<N> {
        std::iter::successors(self.wrapped_operand(n), |&x| self.wrapped_operand(x))
            .last()
            .filter(|&x| self.kind(x) == K::CALL_EXPRESSION || is_qualified(self.kind(x)))
    }
    pub fn asserted_operand(self, n: N) -> Option<N> {
        if self.kind(n) != K::POSTFIX_EXPRESSION {
            return None;
        }
        let mut it = self.sig(n);
        let (a, b, c) = (it.next()?, it.next()?, it.next());
        (c.is_none() && self.text(b) == "!!" && is_qualified(self.kind(a))).then_some(a)
    }
    pub fn trailing_lambda_of_one_arg(self, n: N) -> bool {
        let call = self
            .ancestors(n)
            .find(|&p| self.kind(p) == K::CALL_EXPRESSION)
            .expect("call");
        self.arg_list(call)
            .is_none_or(|l| self.kids(l).filter(|&c| is_argument(self.kind(c))).count() <= 1)
    }
    pub fn long_lambda_call(self, n: N) -> bool {
        if self.kind(n) != K::CALL_EXPRESSION {
            return false;
        }
        let Some(c) = self
            .callee(n)
            .filter(|&c| self.kind(c) == K::REFERENCE_EXPRESSION)
        else {
            return false;
        };
        self.lambda_args(n).next().is_some() && width(self.ref_name(c)) > 10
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
            K::MUL | K::DIV | K::PERC => 1,
            K::PLUS | K::MINUS => ADDITIVE,
            K::RANGE | K::RANGE_UNTIL => RANGE,
            K::IDENTIFIER => INFIX,
            K::IN_KEYWORD | K::NOT_IN => 5,
            K::LT | K::GT | K::LTEQ | K::GTEQ => 6,
            K::EQEQ | K::EXCLEQ | K::EQEQEQ | K::EXCLEQEQEQ => 7,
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
    pub fn is_paren_logical(self, n: N) -> bool {
        if self.kind(n) != K::PARENTHESIZED {
            return false;
        }
        let mut it = self.sig(n);
        let (_, b, c, d) = (it.next(), it.next(), it.next(), it.next());
        c.is_some() && d.is_none() && self.is_logical(b.unwrap())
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
    pub fn parenthesized_names(self, d: N) -> bool {
        self.has(d, K::LPAR)
            && !self.of(d, K::DESTRUCTURING_DECLARATION_ENTRY).any(|e| {
                self.kids(e)
                    .any(|c| matches!(self.kind(c), K::VAL_KEYWORD | K::VAR_KEYWORD | K::EQ))
            })
    }
    pub fn ends_empty_enum_entries(self, n: N) -> bool {
        if self.kind(n) != K::SEMICOLON {
            return false;
        }
        if !self
            .parent(n)
            .and_then(|p| self.parent(p))
            .is_some_and(|c| is_class(self.kind(c)) && self.has_modifier(c, K::ENUM_KEYWORD))
        {
            return false;
        }
        let mut p = self.prev(n);
        while let Some(x) = p {
            if is_decl(self.kind(x)) {
                return false;
            }
            p = self.prev(x)
        }
        true
    }
    pub fn parameter_names(self, literal: N) -> Vec<&'a str> {
        if !self.has(literal, K::ARROW) {
            return vec!["it"];
        }
        let mut out = vec![];
        if let Some(l) = self.param_list(literal) {
            for p in self.of(l, K::VALUE_PARAMETER) {
                match self.find(p, K::DESTRUCTURING_DECLARATION) {
                    Some(d) => out.extend(
                        self.of(d, K::DESTRUCTURING_DECLARATION_ENTRY)
                            .filter_map(|e| self.name(e)),
                    ),
                    None => out.extend(self.name(p)),
                }
            }
        }
        out
    }
    pub fn is_action(self, e: Option<N>, params: &[&str]) -> bool {
        let Some(e) = e else { return false };
        match self.kind(e) {
            K::CALL_EXPRESSION
            | K::IF
            | K::WHEN
            | K::TRY
            | K::RETURN
            | K::THROW
            | K::FOR
            | K::WHILE
            | K::DO_WHILE => true,
            K::DOT_QUALIFIED_EXPRESSION | K::SAFE_ACCESS_EXPRESSION => {
                let (mut root, mut calls) = (e, false);
                while is_qualified(self.kind(root)) {
                    if self.is(self.selector(root), K::CALL_EXPRESSION) {
                        calls = true
                    }
                    root = self.receiver(root)
                }
                let from_param = self.kind(root) == K::REFERENCE_EXPRESSION
                    && params.contains(&self.ref_name(root));
                !from_param && (calls || self.kind(root) == K::CALL_EXPRESSION)
            }
            K::BINARY_EXPRESSION => match self.op_token(e) {
                k if is_assign_op(k) => true,
                K::IDENTIFIER => self.is_action(self.left(e), params),
                _ => self.is_action(self.left(e), params) && self.is_action(self.right(e), params),
            },
            K::PREFIX_EXPRESSION | K::POSTFIX_EXPRESSION => {
                matches!(self.op_token(e), K::PLUSPLUS | K::MINUSMINUS)
                    || self.is_action(self.unary_base(e), params)
            }
            K::PARENTHESIZED
            | K::IS_EXPRESSION
            | K::BINARY_WITH_TYPE
            | K::ARRAY_ACCESS_EXPRESSION => self.is_action(self.expr(e), params),
            _ => false,
        }
    }
    pub fn is_action_lambda(self, n: N) -> bool {
        if self.kind(n) != K::LAMBDA_EXPRESSION {
            return false;
        }
        let lit = self.literal(n);
        let single = self.find(lit, K::BLOCK).and_then(|b| {
            let mut it = self.kids(b).filter(|&c| is_expr(self.kind(c)));
            let a = it.next();
            if it.next().is_some() { None } else { a }
        });
        self.is_action(single, &self.parameter_names(lit))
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
