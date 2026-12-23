use crate::{builder::*, doc::*, tree::*};

struct Operation<'a> {
    first: N,
    rest: &'a [Operand<'a>],
}
struct Operand<'a> {
    node: N,
    operator: N,
    before: &'a [N],
    after: &'a [N],
}
struct InfixLinks<'a> {
    doc: DocRef<'a>,
    always: bool,
}

impl<'a> Layout<'a> {
    fn operator_index(&self, c: &[N]) -> Option<usize> {
        let t = self.syntax;
        let o = c
            .iter()
            .position(|&x| t.kind(x) == K::OPERATION_REFERENCE)?;
        (o >= 1
            && c.len() >= o + 2
            && !t.is_cmt(c[0])
            && !t.is_cmt(*c.last().unwrap())
            && c[1..c.len() - 1]
                .iter()
                .enumerate()
                .all(|(i, &x)| i + 1 == o || t.is_cmt(x)))
        .then_some(o)
    }
    fn flatten(&self, node: N, continues: impl Fn(N) -> bool) -> LayoutResult<Operation<'a>> {
        let mut rest: ArenaVec<Operand<'a>> = self.vec();
        let mut first = node;
        while continues(first) {
            let c = self.sigs(first);
            let o = self.operator_index(c).ok_or(Unsupported)?;
            rest.push(Operand {
                node: *c.last().unwrap(),
                operator: c[o],
                before: &c[1..o],
                after: &c[o + 1..c.len() - 1],
            });
            first = c[0];
        }
        rest.reverse();
        Ok(Operation {
            first,
            rest: rest.into_bump_slice(),
        })
    }
    pub fn elvis(&mut self, node: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let Operation {
            first,
            rest: operands,
        } = self.flatten(node, |n| t.is_elvis(n))?;
        let id = self.new_group();
        let subject = if t.kind(first) == K::BINARY_WITH_TYPE {
            t.wrapped_operand(first).unwrap_or(first)
        } else {
            first
        };
        let (first_doc, first_args) = if subject != first && is_qualified(t.kind(subject)) {
            match self.chain(subject, Some(id)) {
                Ok((x, _)) => {
                    let c = self.sigs(first);
                    let ty = self.type_reference(c[2]);
                    (d.cat(&[x, d.join(&[" ", t.text(c[1]), " "]), ty]), None)
                }
                Err(_) => (self.verbatim(first), None),
            }
        } else if is_qualified(t.kind(first)) {
            match self.chain(first, Some(id)) {
                Ok(x) => x,
                Err(_) => (self.verbatim(first), None),
            }
        } else {
            let h = self.head(first)?;
            (h.doc, h.args.or(h.brace))
        };
        let before: Vec<&[N]> = operands.iter().map(|o| o.before).collect();
        let (leading, trailing) = self.placed_comments(&before);
        let mut rest = self.vec();
        for (i, o) in operands.iter().enumerate() {
            let op = if o.after.is_empty() {
                d.text("?: ")
            } else {
                let c = self.comments_before(o.after, space());
                d.cat(&[d.text("?:"), c])
            };
            let x = self.element(o.node);
            rest.push(d.cat(&[leading[i], op, x, trailing[i + 1]]));
        }
        let rest = rest.into_bump_slice();
        let commented = operands
            .iter()
            .any(|o| !o.before.is_empty() || !o.after.iter().all(|&x| t.leads_item(x)));
        let mut fr = self.vec();
        for r in rest {
            fr.push(space());
            fr.push(*r)
        }
        let flat_rest = d.slice(fr.into_bump_slice());
        let rest_width = flat_rest.width_or_max();
        let pk = t.parent_kind(node);
        let fills = operands.len() == 1 && pk == Some(K::PARENTHESIZED);
        let plain_call = t.kind(subject) == K::CALL_EXPRESSION
            && !pk.is_some_and(is_argument)
            && !commented
            && !fills
            && operands.len() == 1
            && rest_width < SHORT_SIGNATURE;
        let whole = if first_doc.width == HAS_LINE_BREAK || flat_rest.width == HAS_LINE_BREAK {
            UNBOUNDED
        } else {
            first_doc.width + flat_rest.width
        };
        let after_call = !plain_call && !fills && self.makes_call(subject) && whole > VERY_SHORT;
        let short_line = if plain_call {
            d.if_group_broken(
                id,
                empty(),
                empty(),
                Some(d.short(
                    SHORT_SIGNATURE - rest_width,
                    empty(),
                    d.cat(&[d.if_break(hard()), self.too_wide]),
                    true,
                )),
            )
        } else {
            empty()
        };
        let mut lines = self.vec();
        for r in rest {
            lines.push(line());
            lines.push(*r)
        }
        let otherwise = d.cat(&[
            short_line,
            d.indent(self.cfg.indent, &[d.slice(lines.into_bump_slice())]),
        ]);
        let al = self.aligned_after(first_args, rest, otherwise);
        let force =
            commented || operands.len() + self.parenthesized_elvis_count(first) >= 2 || after_call;
        Ok(d.grouped(
            Group::new(d.cat(&[first_doc, trailing[0], al]))
                .force(force)
                .id(Some(id)),
        ))
    }
    fn comments_before(&mut self, comments: &[N], separator: DocRef<'a>) -> DocRef<'a> {
        if comments.is_empty() {
            return separator;
        }
        let d = self.docs;
        let t = self.syntax;
        if comments.iter().all(|&c| t.leads_item(c)) {
            let x = self.comments_then(comments, space());
            return d.cat(&[separator, x]);
        }
        let mut p = self.vec();
        let mut own = false;
        for &c in comments {
            own |= t.nl_before(c);
            p.push(if own { hard() } else { space() });
            own |= t.kind(c) == K::EOL_COMMENT;
            let x = self.comment(c);
            p.push(x)
        }
        p.push(hard());
        d.slice(p.into_bump_slice())
    }
    pub fn assignment(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let c = self.sigs(n);
        ensure(
            c.len() == 3
                && self.kind(c[1]) == K::OPERATION_REFERENCE
                && is_expr(self.kind(c[0]))
                && is_expr(self.kind(c[2])),
        )?;
        let a = self.element(c[0]);
        let i = self.initializer(c[2]);
        Ok(d.cat(&[a, space(), self.txt(c[1]), i]))
    }
    pub fn operation(&mut self, node: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let cont = self.cfg.cont;
        let level = t.precedence(node).ok_or(Unsupported)?;
        if level == INFIX
            && t.is_infix_chain(Some(node))
            && !self.rejects_parentheses(node)
            && let Some(x) = self.infix_chain(node)?
        {
            return Ok(x);
        }
        let operation = self.flatten(node, |n| t.precedence(n) == Some(level))?;
        if level == RANGE {
            return self.range(&operation);
        }
        ensure(operation.rest.iter().all(|o| o.before.is_empty()))?;
        let op_id = self.new_group();
        let operands: &'a [N] = self
            .collect(std::iter::once(operation.first).chain(operation.rest.iter().map(|o| o.node)));
        let operators: &'a [&'a str] =
            self.collect(operation.rest.iter().map(|o| t.text(o.operator)));
        let no_comments = operation.rest.iter().all(|o| o.after.is_empty());
        let mut docs = self.vec();
        for &o in operands {
            let x = if level <= ADDITIVE
                && is_qualified(t.kind(o))
                && t.kind(self.chain_root(o)) == K::CALL_EXPRESSION
            {
                match self.chain(o, Some(op_id)) {
                    Ok(x) => x.0,
                    Err(_) => self.verbatim(o),
                }
            } else {
                self.element(o)
            };
            docs.push(x);
        }
        let docs = docs.into_bump_slice();
        let attached = operators.iter().all(|&o| o == "to")
            || (level > ADDITIVE
                && (docs.iter().any(|x| x.hard)
                    || operands
                        .iter()
                        .any(|o| self.short_script_chains.contains(o))));
        let decider = self.new_group();
        let sep = if attached {
            d.if_group_broken(decider, d.indent(cont, &[hard()]), space(), None)
        } else {
            line()
        };
        let first_root = if is_qualified(t.kind(operands[0])) {
            self.chain_root(operands[0])
        } else {
            operands[0]
        };
        let root_paren = t.kind(first_root) == K::PARENTHESIZED;
        let paren_first =
            !attached && root_paren && !t.is_logical(t.sig(first_root).nth(1).unwrap());
        let op0 = d.join(&[" ", operators[0]]);
        let value_after = |b: &Self| {
            d.fits(
                d.cat(&[space(), docs[1]]),
                space(),
                b.docs.indent(cont, &[hard()]),
            )
        };
        if level <= ADDITIVE
            && operands.len() == 2
            && !root_paren
            && no_comments
            && self.is_plain_value(operands[1])
            && docs[0].hard
            && !docs[1].hard
        {
            return Ok(d.cat(&[docs[0], op0, value_after(self), docs[1]]));
        }
        let chain_first = level > INFIX
            && operands.len() == 2
            && !attached
            && is_qualified(t.kind(operands[0]))
            && no_comments
            && self.is_plain_value(operands[1]);
        let wide = if level == ADDITIVE && self.joins_wide_text(operands, operators, docs) {
            d.if_group_broken(
                op_id,
                empty(),
                empty(),
                Some(d.cat(&[d.if_break(hard()), self.too_wide])),
            )
        } else {
            empty()
        };
        let mark = self.new_mark();
        let mut p = self.vec();
        for (i, op) in operators.iter().enumerate() {
            p.push(space());
            p.push(d.text(op));
            let s = if paren_first && i == 0 {
                d.since(mark, d.fits(d.cat(&[space(), docs[1]]), space(), sep), sep)
            } else {
                sep
            };
            let x = self.comments_before(operation.rest[i].after, s);
            p.push(x);
            p.push(docs[i + 1]);
        }
        let tail = d.slice(p.into_bump_slice());
        let whole = if attached {
            d.cat(&[
                d.grouped(Group::new(empty()).id(Some(decider))),
                docs[0],
                tail,
            ])
        } else if paren_first {
            d.grouped(
                Group::new(d.cat(&[
                    d.mark(mark),
                    d.at_line(docs[0]),
                    wide,
                    d.indent(cont, &[tail]),
                ]))
                .id(Some(op_id)),
            )
        } else {
            d.grouped(Group::new(d.indent(cont, &[docs[0], wide, tail])).id(Some(op_id)))
        };
        if !chain_first {
            return Ok(whole);
        }
        let cb = self.new_group();
        let first = match self.chain(operands[0], Some(cb)) {
            Ok(x) => x.0,
            Err(_) => self.verbatim(operands[0]),
        };
        Ok(d.fits(
            d.flat(d.cat(&[docs[0], op0, space(), docs[1]])),
            whole,
            d.cat(&[
                d.grouped(Group::new(empty()).force(true).id(Some(cb))),
                first,
                op0,
                value_after(self),
                docs[1],
            ]),
        ))
    }
    fn range(&mut self, operation: &Operation<'a>) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let first = self.element(operation.first);
        let mut docs = self.vec();
        for o in operation.rest {
            docs.push(self.element(o.node))
        }
        ensure(
            operation
                .rest
                .iter()
                .flat_map(|o| o.before.iter().chain(o.after))
                .all(|&c| t.inline_comment(c)),
        )?;
        let mut p = self.vec();
        p.push(first);
        for (o, doc) in operation.rest.iter().zip(docs) {
            let operator = t.text(o.operator);
            p.push(self.spaced_comments(o.before));
            p.push(if self.cfg.range_spaces {
                d.join(&[" ", operator, " "])
            } else {
                d.text(operator)
            });
            p.push(self.comments_then(o.after, space()));
            p.push(doc);
        }
        Ok(d.slice(p.into_bump_slice()))
    }
    fn joins_wide_text(&self, operands: &[N], operators: &[&str], docs: &[DocRef<'a>]) -> bool {
        !self.in_template
            && operators.iter().all(|&o| o == "+")
            && operands
                .iter()
                .filter(|&&o| self.is_text_with_spaces(o))
                .count()
                > 1
            && docs.iter().map(|x| x.width.max(0)).sum::<i32>() + operators.len() as i32 * 3
                > SHORT_SIGNATURE
    }
    fn infix_chain(&mut self, n: N) -> LayoutResult<Option<DocRef<'a>>> {
        let d = self.docs;
        let Some(l) = self.infix_links(n)? else {
            return Ok(None);
        };
        if self.is_inside_brackets(n) {
            return Ok(Some(d.grouped(Group::new(l.doc).force(l.always))));
        }
        let id = self.new_group();
        self.brace_groups.push(id);
        Ok(Some(
            d.grouped(
                Group::new(d.cat(&[
                    d.if_break(d.text("(")),
                    d.indent(self.cfg.indent, &[soft(), l.doc]),
                    soft(),
                    d.if_break(d.text(")")),
                ]))
                .force(l.always)
                .id(Some(id)),
            ),
        ))
    }
    fn infix_links(&mut self, n: N) -> LayoutResult<Option<InfixLinks<'a>>> {
        let d = self.docs;
        let t = self.syntax;
        let calls = self.flatten(n, |n| t.precedence(n) == Some(INFIX))?;
        let before: Vec<&[N]> = calls.rest.iter().map(|o| o.before).collect();
        let (leading, trailing) = self.placed_comments(&before);
        let mut docs = vec![];
        let mut joins = false;
        let mut starts_with_name = t.kind(calls.first) == K::REFERENCE_EXPRESSION;
        for o in std::iter::once(calls.first).chain(calls.rest.iter().map(|c| c.node)) {
            let split = (o == calls.first)
                .then(|| self.split_first_call(o))
                .flatten();
            starts_with_name |= split.is_some();
            let x = split.unwrap_or_else(|| self.element(o));
            docs.push(x);
            joins |= x.hard
                && (t.kind(o) == K::LAMBDA_EXPRESSION
                    || (t.kind(o) == K::CALL_EXPRESSION && t.has(o, K::LAMBDA_ARGUMENT)));
        }
        if joins {
            return Ok(None);
        }
        let mut p = self.vec();
        for (i, c) in calls.rest.iter().enumerate() {
            let b = self.comments_before(c.after, space());
            p.push(line());
            p.push(d.cat(&[
                leading[i],
                self.txt(c.operator),
                b,
                docs[i + 1],
                trailing[i + 1],
            ]));
        }
        let doc = d.indent(
            self.cfg.cont,
            &[docs[0], trailing[0], d.slice(p.into_bump_slice())],
        );
        let in_own_parentheses = t
            .parent(n)
            .filter(|&p| t.kind(p) == K::PARENTHESIZED)
            .is_some_and(|p| !t.parent(p).is_some_and(|x| self.is_operator(x)));
        let has_clause = calls
            .rest
            .iter()
            .any(|c| t.kind(c.node) == K::PARENTHESIZED);
        let is_query = starts_with_name
            && (has_clause || in_own_parentheses)
            && !self.is_in_condition_or_template(n);
        Ok(Some(InfixLinks {
            doc,
            always: is_query
                || doc.width_or_max() > SHORT_SIGNATURE
                || calls
                    .rest
                    .iter()
                    .flat_map(|c| c.before)
                    .any(|&c| !t.inline_comment(c)),
        }))
    }
    fn is_operator(&self, n: N) -> bool {
        self.is_operator_expression(n) || self.kind(n) == K::POSTFIX_EXPRESSION
    }
    fn is_in_condition_or_template(&self, n: N) -> bool {
        let t = self.syntax;
        if t.ancestors(n)
            .any(|a| t.kind(a) == K::LONG_STRING_TEMPLATE_ENTRY)
        {
            return true;
        }
        let (mut c, mut p) = (n, t.parent(n));
        while let Some(x) = p.filter(|&x| {
            self.is_operator(x)
                || matches!(
                    t.kind(x),
                    K::PARENTHESIZED | K::ARRAY_ACCESS_EXPRESSION | K::CALL_EXPRESSION
                )
                || (is_qualified(t.kind(x)) && t.receiver(x) == c)
        }) {
            c = x;
            p = t.parent(x)
        }
        p.is_some_and(|x| match t.kind(x) {
            K::CONDITION
            | K::LOOP_RANGE
            | K::WHEN_CONDITION_EXPRESSION
            | K::WHEN_CONDITION_IN_RANGE
            | K::WHEN_ENTRY_GUARD => true,
            K::WHEN => t.expr(x) == Some(c),
            _ => false,
        })
    }
    fn split_first_call(&mut self, n: N) -> Option<DocRef<'a>> {
        let t = self.syntax;
        if t.kind(n) != K::DOT_QUALIFIED_EXPRESSION {
            return None;
        }
        let &[receiver, dot, call] = self.sigs(n) else {
            return None;
        };
        if t.kind(receiver) != K::REFERENCE_EXPRESSION
            || t.kind(call) != K::CALL_EXPRESSION
            || t.values(call).next().is_none()
        {
            return None;
        }
        let receiver = self.element(receiver);
        let call = self.element(call);
        Some(self.docs.cat(&[receiver, soft(), self.txt(dot), call]))
    }
    fn is_inside_brackets(&self, n: N) -> bool {
        self.syntax
            .ancestors(n)
            .find_map(|p| match self.kind(p) {
                K::PARENTHESIZED
                | K::VALUE_ARGUMENT_LIST
                | K::VALUE_PARAMETER_LIST
                | K::COLLECTION_LITERAL_EXPRESSION
                | K::WHEN
                | K::INDICES
                | K::CONDITION
                | K::LOOP_RANGE => Some(true),
                K::BLOCK
                | K::CLASS_BODY
                | K::FUNCTION_LITERAL
                | K::WHEN_ENTRY
                | K::THEN
                | K::ELSE
                | K::LONG_STRING_TEMPLATE_ENTRY => Some(false),
                _ => None,
            })
            .unwrap_or(false)
    }
    fn rejects_parentheses(&self, n: N) -> bool {
        let t = self.syntax;
        if self.is_inside_brackets(n) {
            return false;
        }
        let start = t.start(n);
        let (mut last, mut annotated, mut cur) = (n, false, Some(n));
        while let Some(x) = cur.filter(|&x| t.start(x) == start && t.kind(x) != K::BLOCK) {
            last = x;
            annotated |= t.parent_kind(x) == Some(K::ANNOTATED_EXPRESSION);
            cur = t.parent(x)
        }
        annotated
            || std::iter::successors(t.prev_sig(last), |&p| t.prev_sig(p))
                .find(|&p| !t.is_cmt(p))
                .is_some_and(|p| is_class_or_object(t.kind(p)) && !t.has(p, K::CLASS_BODY))
    }
    fn is_text_with_spaces(&self, n: N) -> bool {
        self.kind(n) == K::STRING_TEMPLATE
            && self
                .of(n, K::LITERAL_STRING_TEMPLATE_ENTRY)
                .any(|e| self.text(e).contains(' '))
    }
    fn is_plain_value(&self, n: N) -> bool {
        match self.kind(n) {
            K::REFERENCE_EXPRESSION | K::THIS_EXPRESSION | K::STRING_TEMPLATE => true,
            K::DOT_QUALIFIED_EXPRESSION => {
                self.is_plain_value(self.receiver(n))
                    && self.is(self.selector(n), K::REFERENCE_EXPRESSION)
            }
            k => is_constant(k),
        }
    }
    fn makes_call(&self, n: N) -> bool {
        match self.kind(n) {
            K::DOT_QUALIFIED_EXPRESSION | K::SAFE_ACCESS_EXPRESSION => {
                self.is(self.selector(n), K::CALL_EXPRESSION) || self.makes_call(self.receiver(n))
            }
            K::CALL_EXPRESSION => true,
            K::POSTFIX_EXPRESSION => self.unary_base(n).is_some_and(|b| self.makes_call(b)),
            _ => false,
        }
    }
    fn parenthesized_elvis_count(&self, n: N) -> usize {
        let root = if is_qualified(self.kind(n)) {
            self.chain_root(n)
        } else {
            n
        };
        if self.kind(root) != K::PARENTHESIZED {
            return 0;
        }
        let (mut cur, mut k) = (self.expr(root), 0);
        while let Some(x) = cur.filter(|&x| self.is_elvis(x)) {
            k += 1;
            cur = self.syntax.sig(x).next()
        }
        k
    }
    pub fn chain_root(&self, mut n: N) -> N {
        while is_qualified(self.kind(n)) {
            n = self.receiver(n)
        }
        n
    }

    pub fn logical(&mut self, node: N, o: Logical) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let (mut operands, mut operators, mut comments): (
            ArenaVec<N>,
            ArenaVec<&'a str>,
            ArenaVec<&'a [N]>,
        ) = (self.vec(), self.vec(), self.vec());
        let mut pending: ArenaVec<(&'a [N], usize)> = self.vec();
        let mut next = Some(node);
        loop {
            match next {
                None => {
                    let Some((c, i)) = pending.pop() else { break };
                    operators.push(t.text(c[i]));
                    comments.push(if c.len() == 3 {
                        &[]
                    } else {
                        self.collect(c[1..c.len() - 1].iter().copied().filter(|&x| x != c[i]))
                    });
                    next = c.last().copied();
                }
                Some(n) if t.is_logical(n) => {
                    let c = self.sigs(n);
                    let i = self.operator_index(c).ok_or(Unsupported)?;
                    pending.push((c, i));
                    next = Some(c[0])
                }
                Some(n) => {
                    operands.push(n);
                    next = None
                }
            }
        }
        let id = self.new_group();
        let mut docs = self.vec();
        for &x in &operands {
            let y = if t.is_paren_logical(x) {
                self.parenthesized_logical(
                    x,
                    if o.own {
                        None
                    } else if o.nested {
                        o.break_with
                    } else {
                        Some(id)
                    },
                )?
                .0
            } else {
                self.element(x)
            };
            docs.push(y);
        }
        let width = if docs.iter().any(|x| x.width == HAS_LINE_BREAK) {
            UNBOUNDED
        } else {
            docs.iter().map(|x| x.width).sum::<i32>()
                + operators.iter().map(|x| x.len() as i32 + 2).sum::<i32>()
        };
        let wide =
            (!o.parenthesized || self.logical_operand_count(node) > 2) && width > SHORT_SIGNATURE;
        if wide {
            for (i, x) in docs.iter_mut().enumerate() {
                if t.is_paren_logical(operands[i])
                    && let DocKind::Group(g) = x.kind
                {
                    *x = d.grouped(g.with(None))
                }
            }
        }
        let sep = if wide {
            hard()
        } else {
            match o.break_with {
                None => line(),
                Some(b) => d.if_group_broken(b, hard(), line(), None),
            }
        };
        let mut p = self.vec();
        for (i, op) in operators.iter().enumerate() {
            p.push(space());
            p.push(d.text(op));
            let x = self.comments_before(comments[i], sep);
            p.push(x);
            p.push(docs[i + 1])
        }
        let tail = d.slice(p.into_bump_slice());
        let first = docs[0];
        if o.nested {
            return Ok(d.cat(&[first, tail]));
        }
        let lead = if o.after_equals && wide && !first.hard && first.width != HAS_LINE_BREAK {
            let w = 1 + first.width + 1 + operators[0].len() as i32;
            let s = d.short(SHORT_SIGNATURE - w, space(), hard(), true);
            match o.breaks_with {
                None => s,
                Some(g) => d.if_group_broken(g, space(), s, None),
            }
        } else if o.after_equals {
            space()
        } else {
            empty()
        };
        Ok(d.grouped(
            Group::new(d.indent(self.cfg.cont, &[lead, first, tail]))
                .id(Some(id))
                .with(o.breaks_with),
        ))
    }
    pub fn parenthesized_logical(
        &mut self,
        n: N,
        break_with: Option<GroupId>,
    ) -> LayoutResult<(DocRef<'a>, GroupId)> {
        let d = self.docs;
        let id = self.new_group();
        let inner = self.syntax.sig(n).nth(1).unwrap();
        let x = self.logical(
            inner,
            Logical {
                break_with: Some(id),
                nested: true,
                parenthesized: true,
                ..Default::default()
            },
        )?;
        Ok((
            d.grouped(
                Group::new(d.cat(&[
                    d.text("("),
                    d.indent(self.cfg.indent, &[soft(), x]),
                    soft(),
                    d.text(")"),
                ]))
                .id(Some(id))
                .with(break_with),
            ),
            id,
        ))
    }
    pub fn parenthesized(&mut self, n: N, id: GroupId) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let c = self.sigs(n);
        ensure(c.len() == 3 && !c.iter().any(|&x| t.is_cmt(x)))?;
        if t.is_logical(c[1]) {
            return Ok(self.parenthesized_logical(n, None)?.0);
        }
        let links = if t.is_paren_infix_chain(n) {
            self.infix_links(c[1])?
        } else {
            None
        };
        let (x, force) = match links {
            Some(l) => (l.doc, l.always),
            None => (self.element(c[1]), false),
        };
        if matches!(
            t.kind(c[1]),
            K::LAMBDA_EXPRESSION | K::WHEN | K::TRY | K::OBJECT_LITERAL
        ) {
            return Ok(d.cat(&[d.text("("), x, d.text(")")]));
        }
        Ok(d.grouped(
            Group::new(d.cat(&[
                d.text("("),
                d.indent(self.cfg.indent, &[soft(), x]),
                soft(),
                d.text(")"),
            ]))
            .force(force || t.ends_with_line_comment(c[1]))
            .id(Some(id)),
        ))
    }
    pub fn prefix_expression(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let c = self.sigs(n);
        ensure(
            c.len() == 2 && self.kind(c[0]) == K::OPERATION_REFERENCE && is_expr(self.kind(c[1])),
        )?;
        let (op, x) = (self.syntax.text(c[0]), self.syntax.text(c[1]).as_bytes()[0]);
        let sep = if matches!(x, b'+' | b'-') && *op.as_bytes().last().unwrap() == x {
            space()
        } else {
            empty()
        };
        let e = self.element(c[1]);
        Ok(d.cat(&[d.text(op), sep, e]))
    }
    pub fn postfix_expression(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let c = self.sigs(n);
        ensure(
            c.len() == 2 && self.kind(c[1]) == K::OPERATION_REFERENCE && is_expr(self.kind(c[0])),
        )?;
        let x = self.element(c[0]);
        Ok(self.docs.cat(&[x, self.txt(c[1])]))
    }
    pub fn type_check(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let c = self.sigs(n);
        ensure(
            c.len() == 3
                && self.kind(c[1]) == K::OPERATION_REFERENCE
                && is_expr(self.kind(c[0]))
                && self.kind(c[2]) == K::TYPE_REFERENCE,
        )?;
        let x = self.element(c[0]);
        let ty = self.type_reference(c[2]);
        Ok(d.cat(&[x, space(), self.txt(c[1]), space(), ty]))
    }
    pub fn logical_operand_count(&self, n: N) -> i32 {
        let t = self.syntax;
        if t.is_logical(n) {
            let mut it = t.sig(n).filter(|&c| !t.is_cmt(c));
            let a = it.next().unwrap();
            let b = it.last().unwrap();
            return self.logical_operand_count(a) + self.logical_operand_count(b);
        }
        if t.is_paren_logical(n) {
            return self.logical_operand_count(t.sig(n).nth(1).unwrap());
        }
        1
    }
}
