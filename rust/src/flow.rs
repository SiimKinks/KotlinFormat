use crate::{builder::*, doc::*, text::has_nl, tree::*};
impl<'a> Layout<'a> {
    fn if_part(&self, n: N, k: K) -> Option<N> {
        self.expr_under(n, k)
    }
    fn no_comments(&self, n: N) -> LayoutResult<()> {
        ensure(!self.kids(n).any(|c| self.is_cmt(c)))
    }
    pub fn if_expression(
        &mut self,
        node: N,
        break_with: Option<GroupId>,
        carried: &[N],
        end_of_chain: Option<N>,
    ) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let condition = self.if_part(node, K::CONDITION).ok_or(Unsupported)?;
        let then = self.if_part(node, K::THEN).ok_or(Unsupported)?;
        let otherwise = self.if_part(node, K::ELSE);
        let c = self.sigs(node);
        let at = |k: K| c.iter().position(|&x| t.kind(x) == k);
        let (Some(ce), Some(ti)) = (at(K::RPAR), at(K::THEN)) else {
            return Err(Unsupported);
        };
        ensure(!c[..ce].iter().any(|&x| t.is_cmt(x)))?;
        let after_condition = &c[ce + 1..ti];
        let (after_then, after_else): (&[N], &[N]) = match at(K::ELSE_KEYWORD) {
            None => (&c[ti + 1..], &[]),
            Some(ek) => (&c[ti + 1..ek], &c[ek + 1..at(K::ELSE).ok_or(Unsupported)?]),
        };
        let (end_of_then, before_else) =
            after_then.split_at(after_then.iter().take_while(|&&x| !t.nl_before(x)).count());
        let (inline_else, else_comments) = after_else.split_at(
            after_else
                .iter()
                .take_while(|&&x| t.inline_comment(x))
                .count(),
        );
        let opens = |x: N| t.kind(x) == K::EOL_COMMENT && !t.nl_before(x);
        let opening = after_condition
            .first()
            .copied()
            .filter(|&x| carried.is_empty() && opens(x));
        let else_if = t.is(otherwise, K::IF);
        let else_opening = else_comments
            .first()
            .copied()
            .filter(|&x| before_else.is_empty() && !else_if && opens(x));
        let cond = self.if_condition(condition)?;
        let id = self.new_group();
        let else_doc = match otherwise {
            None => empty(),
            Some(o) => {
                let leading: Vec<N> = before_else
                    .iter()
                    .copied()
                    .chain(
                        else_comments
                            .iter()
                            .copied()
                            .filter(|&x| Some(x) != else_opening),
                    )
                    .collect();
                let i = self.comments_then(inline_else, space());
                let b = if else_if {
                    self.if_expression(o, Some(id), &leading, end_of_chain)?
                } else {
                    self.branch(o, id, else_opening, &leading, end_of_chain.as_slice())?
                };
                d.cat(&[d.text(" else "), i, b])
            }
        };
        let leading: Vec<N> = carried
            .iter()
            .copied()
            .chain(
                after_condition
                    .iter()
                    .copied()
                    .filter(|&x| Some(x) != opening),
            )
            .collect();
        let trailing: Vec<N> = end_of_then
            .iter()
            .copied()
            .chain(end_of_chain.filter(|_| otherwise.is_none()))
            .collect();
        let then_doc = self.branch(then, id, opening, &leading, &trailing)?;
        let pk = t.parent_kind(node);
        if pk != Some(K::ELSE) {
            self.claimed.extend(end_of_chain)
        }
        let doc = d.cat(&[d.text("if "), cond, space(), then_doc, else_doc]);
        let long = pk == Some(K::BLOCK) && doc.width_or_max() > SHORT_IF;
        let force = self.has_if_comments(node) || long;
        Ok(d.grouped(Group::new(doc).force(force).id(Some(id)).with(break_with)))
    }
    pub fn end_of_chain(&mut self, node: N) -> Option<N> {
        let t = self.syntax;
        if !self.has_if_comments(node) {
            return None;
        }
        let mut last = node;
        while let Some(e) = self.if_part(last, K::ELSE).filter(|&e| t.kind(e) == K::IF) {
            last = e
        }
        if t.is(
            self.if_part(last, K::ELSE)
                .or_else(|| self.if_part(last, K::THEN)),
            K::BLOCK,
        ) {
            return None;
        }
        let p = t.parent(node)?;
        let pk = t.kind(p);
        if (pk == K::BLOCK && t.parent_kind(p) == Some(K::WHEN_ENTRY))
            || (pk != K::BLOCK && !is_decl(pk))
        {
            return None;
        }
        let next = t.next(node)?;
        let next = if is_ws(t.kind(next)) && !has_nl(t.text(next)) {
            t.next(next)?
        } else {
            next
        };
        (t.kind(next) == K::EOL_COMMENT).then_some(next)
    }
    fn has_if_comments(&mut self, n: N) -> bool {
        if let Some(&b) = self.if_comments.get(&n) {
            return b;
        }
        let b = self.syntax.kids(n).any(|c| self.is_cmt(c))
            || match self.if_part(n, K::ELSE) {
                Some(e) if self.kind(e) == K::IF => self.has_if_comments(e),
                _ => false,
            };
        self.if_comments.insert(n, b);
        b
    }
    pub fn if_body_measured(&mut self, node: N, doc: DocRef<'a>) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let Some(id) = self.body_group() else {
            return Ok(doc);
        };
        let Some(c) = self.if_part(node, K::CONDITION) else {
            return Ok(doc);
        };
        let c = self.if_condition(c)?;
        let first = d.cat(&[
            d.text(" if "),
            d.flat(c),
            d.text(" {"),
            d.short(SHORT_SIGNATURE, hard(), self.too_wide, true),
        ]);
        let undecided = if self.has_block_branch(node) {
            first
        } else {
            d.fits(d.flat(doc), doc, first)
        };
        Ok(d.if_group_broken(id, doc, doc, Some(undecided)))
    }
    fn has_block_branch(&self, n: N) -> bool {
        let block =
            |b: Option<N>| b.is_some_and(|b| self.kind(b) == K::BLOCK && self.expr(b).is_some());
        if block(self.if_part(n, K::THEN)) {
            return true;
        }
        match self.if_part(n, K::ELSE) {
            Some(e) if self.kind(e) == K::IF => self.has_block_branch(e),
            e => block(e),
        }
    }
    pub fn when_expression(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let c = self.list(n);
        let (Some(open), Some(close)) = (
            c.iter().position(|&x| t.kind(x) == K::LBRACE),
            c.iter().rposition(|&x| t.kind(x) == K::RBRACE),
        ) else {
            return Err(Unsupported);
        };
        ensure(
            open <= close
                && !c[..open]
                    .iter()
                    .any(|&x| t.is_cmt(x) || t.ends_with_line_comment(x)),
        )?;
        let inner = &c[open + 1..close];
        let opening = self.opening_comment(inner);
        let rest = &inner[opening.len()..];
        let semi = |x: N| t.kind(x) == K::SEMICOLON;
        ensure(
            rest.iter()
                .all(|&x| !semi(x) || t.prev_sig(x).is_some_and(|p| t.kind(p) == K::WHEN_ENTRY)),
        )?;
        let nodes: &'a [N] = self.collect(rest.iter().copied().filter(|&x| !semi(x)));
        let entries = self.members(
            nodes,
            |b, e| {
                let x = b.when_entry(e)?;
                Ok(
                    if t.next_sig(e).is_some_and(|s| t.kind(s) == K::SEMICOLON) {
                        d.cat(&[x, d.text(";")])
                    } else {
                        x
                    },
                )
            },
            |_, _| false,
            false,
        )?;
        let h = self.when_header(n);
        let head = d.cat(&[h, d.text(" {")]);
        let head = self.opened(head, opening);
        Ok(d.cat(&[
            head,
            d.indent(
                self.cfg.indent,
                &[hard(), d.slice(entries.into_bump_slice())],
            ),
            hard(),
            d.text("}"),
        ]))
    }
    pub fn when_header(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        match self.find(n, K::PROPERTY).or_else(|| self.expr(n)) {
            None => d.text("when"),
            Some(s) => {
                let x = self.element(s);
                d.cat(&[d.text("when ("), x, d.text(")")])
            }
        }
    }
    fn when_entry(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        ensure(t.kind(n) == K::WHEN_ENTRY)?;
        let body = t.expr(n).ok_or(Unsupported)?;
        let c = self.sigs(n);
        let arrow = c
            .iter()
            .position(|&x| t.kind(x) == K::ARROW)
            .ok_or(Unsupported)?;
        ensure(!c[..arrow].iter().any(|&x| t.is_cmt(x)))?;
        let guard = t.find(n, K::WHEN_ENTRY_GUARD);
        let conditions = if t.has(n, K::ELSE_KEYWORD) && guard.is_none() {
            d.text("else")
        } else {
            let mut p = self.vec();
            let mut k = 0;
            for x in t.kids(n).filter(|&x| is_when_condition(t.kind(x))) {
                if k > 0 {
                    p.push(d.text(","));
                    p.push(line())
                }
                k += 1;
                let y = self.when_condition(x)?;
                p.push(y)
            }
            d.grouped(Group::new(d.slice(p.into_bump_slice())).force(k > 1))
        };
        let guard = match guard {
            Some(g) => self.when_guard(g)?,
            None => empty(),
        };
        let body_doc = if t.kind(body) == K::BLOCK {
            self.block(body)?
        } else {
            self.element(body)
        };
        let after = &c[arrow + 1..];
        let k = after.iter().take_while(|&&x| t.is_cmt(x)).count();
        ensure(!after[k..].iter().any(|&x| t.is_cmt(x)))?;
        if k == 0 {
            return Ok(d.cat(&[conditions, guard, d.text(" -> "), d.at_line(body_doc)]));
        }
        let (same, own) =
            after[..k].split_at(after[..k].iter().take_while(|&&x| !t.nl_before(x)).count());
        let s = self.spaced_comments(same);
        let o = self.comments_then(own, hard());
        Ok(d.cat(&[
            conditions,
            guard,
            d.text(" ->"),
            s,
            d.indent(self.cfg.indent, &[hard(), o, body_doc]),
        ]))
    }
    fn when_guard(&mut self, g: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        self.no_comments(g)?;
        let e = self.expr(g).ok_or(Unsupported)?;
        if self.is_logical(e)
            && let Ok((x, force, id)) = self.when_group(e)
        {
            return Ok(d.grouped(
                Group::new(d.cat(&[d.text(" if"), d.indent(self.cfg.cont, &[line(), x])]))
                    .force(force)
                    .id(Some(id)),
            ));
        }
        let x = self.element(e);
        Ok(d.cat(&[d.text(" if "), x]))
    }
    fn when_group(&mut self, n: N) -> LayoutResult<(DocRef<'a>, bool, GroupId)> {
        let id = self.new_group();
        let x = self.logical(
            n,
            Logical {
                break_with: Some(id),
                nested: true,
                own: true,
                ..Default::default()
            },
        )?;
        Ok((
            x,
            self.logical_operand_count(n) > 2 && x.width_or_max() > VERY_SHORT,
            id,
        ))
    }
    fn when_condition(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        self.no_comments(n)?;
        Ok(match t.kind(n) {
            K::WHEN_CONDITION_EXPRESSION => {
                let e = t.expr(n).ok_or(Unsupported)?;
                if t.is_logical(e)
                    && let Ok((x, force, id)) = self.when_group(e)
                {
                    d.grouped(
                        Group::new(d.indent(self.cfg.cont, &[x]))
                            .force(force)
                            .id(Some(id)),
                    )
                } else {
                    self.element(e)
                }
            }
            K::WHEN_CONDITION_IS_PATTERN => {
                let ty = t.find(n, K::TYPE_REFERENCE).ok_or(Unsupported)?;
                let x = self.type_reference(ty);
                d.cat(&[d.text(if t.has(n, K::NOT_IS) { "!is " } else { "is " }), x])
            }
            K::WHEN_CONDITION_IN_RANGE => {
                let o = t.op_ref(n);
                let r = t.next_expr(o).ok_or(Unsupported)?;
                let x = self.element(r);
                d.cat(&[self.txt(o), space(), x])
            }
            _ => return Err(Unsupported),
        })
    }
    pub fn for_loop(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let p = t.find(n, K::VALUE_PARAMETER).ok_or(Unsupported)?;
        let r = t.expr_under(n, K::LOOP_RANGE).ok_or(Unsupported)?;
        let a = self.lambda_parameter(p);
        let b = self.element(r);
        let head = d.cat(&[a, d.text(" in "), b]);
        let head = if t.kind(r) == K::CALL_EXPRESSION {
            d.cat(&[d.text("("), head, d.text(")")])
        } else {
            d.group(&[
                d.text("("),
                d.indent(self.cfg.indent, &[soft(), head]),
                soft(),
                d.text(")"),
            ])
        };
        let body = self.loop_body(n)?;
        Ok(d.cat(&[d.text("for "), head, space(), body]))
    }
    pub fn while_loop(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let c = self.if_condition(t.expr_under(n, K::CONDITION).ok_or(Unsupported)?)?;
        if t.expr_under(n, K::BODY).is_none() && !t.kids(n).any(|c| t.is_cmt(c)) {
            return Ok(d.cat(&[d.text("while "), c]));
        }
        let b = self.loop_body(n)?;
        Ok(d.cat(&[d.text("while "), c, space(), b]))
    }
    pub fn do_while_loop(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let b = self.loop_body(n)?;
        let c = self.if_condition(self.expr_under(n, K::CONDITION).ok_or(Unsupported)?)?;
        Ok(d.cat(&[d.text("do "), b, d.text(" while "), c]))
    }
    fn loop_body(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let container = self.find(n, K::BODY).ok_or(Unsupported)?;
        let b = self
            .expr(container)
            .filter(|&b| self.kind(b) == K::BLOCK)
            .ok_or(Unsupported)?;
        self.no_comments(n)?;
        self.no_comments(container)?;
        self.block(b)
    }
    pub fn try_expression(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        self.no_comments(n)?;
        let mut p = self.vec();
        p.push(d.text("try "));
        let b = self.block(t.find(n, K::BLOCK).expect("try block"))?;
        p.push(b);
        for c in t.of(n, K::CATCH) {
            self.no_comments(c)?;
            p.push(d.text(" catch "));
            let x = self.parameters(t.param_list(c).ok_or(Unsupported)?);
            p.push(x);
            p.push(space());
            let x = self.block(t.expr(c).ok_or(Unsupported)?)?;
            p.push(x);
        }
        if let Some(f) = t.find(n, K::FINALLY) {
            self.no_comments(f)?;
            p.push(d.text(" finally "));
            let x = self.block(t.find(f, K::BLOCK).expect("finally block"))?;
            p.push(x)
        }
        Ok(d.slice(p.into_bump_slice()))
    }
    fn braces_would_split(&self, n: N) -> bool {
        let t = self.syntax;
        t.kids(n).any(|c| {
            if t.is_cmt(c) {
                let own_line = t.kind(c) == K::EOL_COMMENT || t.nl_before(c) || t.nl_after(c);
                return own_line
                    && t.next_code(c).is_some_and(|x| match t.kind(x) {
                        K::TYPE_ARGUMENT_LIST | K::VALUE_ARGUMENT_LIST | K::INDICES => true,
                        K::LAMBDA_ARGUMENT => !t.kids(n).any(|a| {
                            a < c
                                && matches!(
                                    t.kind(a),
                                    K::TYPE_ARGUMENT_LIST
                                        | K::VALUE_ARGUMENT_LIST
                                        | K::LAMBDA_ARGUMENT
                                )
                        }),
                        K::COLONCOLON | K::QUEST => is_expr(t.kind(n)),
                        K::OPERATION_REFERENCE => {
                            !matches!(t.text(x), "&&" | "||" | "?:" | "as" | "as?")
                        }
                        _ => t.kind(n) == K::RETURN,
                    });
            }
            !matches!(
                t.kind(c),
                K::PARENTHESIZED
                    | K::VALUE_ARGUMENT_LIST
                    | K::VALUE_PARAMETER_LIST
                    | K::COLLECTION_LITERAL_EXPRESSION
                    | K::INDICES
                    | K::CONDITION
                    | K::LOOP_RANGE
                    | K::LAMBDA_EXPRESSION
                    | K::BLOCK
                    | K::CLASS_BODY
                    | K::WHEN
                    | K::STRING_TEMPLATE
            ) && self.braces_would_split(c)
        })
    }
    fn branch(
        &mut self,
        e: N,
        id: GroupId,
        opening: Option<N>,
        leading: &[N],
        trailing: &[N],
    ) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        if self.kind(e) == K::BLOCK {
            ensure(opening.is_none() && leading.is_empty() && trailing.is_empty())?;
            return self.block(e);
        }
        ensure(self.unlabeled(e).is_none_or(|b| self.kind(b) != K::BLOCK))?;
        ensure(!self.braces_would_split(e))?;
        self.brace_groups.push(id);
        let doc = self.element(e);
        let o = self.spaced_comments(opening.as_slice());
        let l = self.comments_then(leading, hard());
        let t = self.spaced_comments(trailing);
        let broken = d.cat(&[
            d.text("{"),
            o,
            d.indent(self.cfg.indent, &[hard(), l, doc, t]),
            hard(),
            d.text("}"),
        ]);
        Ok(d.if_group_broken(
            id,
            broken,
            doc,
            Some(d.cat(&[d.if_break(d.cat(&[d.text("{"), hard()])), doc])),
        ))
    }
    fn if_condition(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        if self.kind(n) == K::CALL_EXPRESSION {
            let x = self.element(n);
            return Ok(d.cat(&[d.text("("), x, d.text(")")]));
        }
        let id = self.new_group();
        let x = if self.is_logical(n) {
            self.logical(
                n,
                Logical {
                    break_with: Some(id),
                    nested: true,
                    ..Default::default()
                },
            )?
        } else {
            self.element(n)
        };
        Ok(d.grouped(
            Group::new(d.cat(&[
                d.text("("),
                d.indent(self.cfg.indent, &[soft(), x]),
                soft(),
                d.text(")"),
            ]))
            .id(Some(id)),
        ))
    }
    pub fn jump(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let mut p = self.vec();
        for c in self.syntax.sig(n) {
            let k = self.kind(c);
            if is_comment(k) {
                return Err(Unsupported);
            }
            if is_keyword(k) || matches!(k, K::LABEL | K::LABEL_QUALIFIER) {
                p.push(self.atom(c)?)
            } else {
                p.push(space());
                let x = self.element(c);
                p.push(x)
            }
        }
        Ok(self.docs.slice(p.into_bump_slice()))
    }
}
