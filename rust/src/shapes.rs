use crate::{
    text::{has_nl, width},
    tree::*,
};

const LONG_CALL_NAME: i32 = 10;

impl<'a> Syntax<'a> {
    pub fn inline_comment(self, n: N) -> bool {
        self.leads_item(n) && !self.nl_before(n)
    }
    pub fn leads_item(self, n: N) -> bool {
        self.kind(n) == K::BLOCK_COMMENT && !has_nl(self.text(n)) && !self.nl_after(n)
    }
    pub fn precedes_accessor(self, n: N) -> bool {
        self.next_code(n)
            .is_some_and(|x| matches!(self.kind(x), K::PROPERTY_ACCESSOR | K::BACKING_FIELD))
    }
    pub fn follows_equals(self, n: N) -> bool {
        if !matches!(
            self.parent_kind(n),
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
        self.lambda_args(n).next().is_some() && width(self.ref_name(c)) > LONG_CALL_NAME
    }
    pub fn is_paren_logical(self, n: N) -> bool {
        if self.kind(n) != K::PARENTHESIZED {
            return false;
        }
        let mut it = self.sig(n);
        let (_, b, c, d) = (it.next(), it.next(), it.next(), it.next());
        c.is_some() && d.is_none() && self.is_logical(b.unwrap())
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
}
