use crate::{builder::*, doc::*, or_verbatim, text::collapse, tree::*};

#[derive(Clone, Copy)]
pub struct Head<'a> {
    pub doc: DocRef<'a>,
    pub args: Option<GroupId>,
    pub brace: Option<GroupId>,
}
impl<'a> Head<'a> {
    fn new(doc: DocRef<'a>) -> Self {
        Head {
            doc,
            args: None,
            brace: None,
        }
    }
}

impl<'a> Layout<'a> {
    pub fn call(
        &mut self,
        n: N,
        args_id: Option<GroupId>,
        lambda_id: Option<GroupId>,
    ) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let children = self.sigs(n);
        let is_call = t.kind(n) == K::CALL_EXPRESSION;
        let values = if is_call { t.values(n).count() } else { 0 };
        let nested = is_call
            && t.values(n)
                .any(|v| t.expr(v).is_some_and(|e| self.holds_multi(e)));
        let has = |k: K| children.iter().any(|&c| t.kind(c) == k);
        let id = match args_id {
            Some(_) => args_id,
            None if nested
                || values >= 2
                || (has(K::LAMBDA_ARGUMENT) && has(K::VALUE_ARGUMENT_LIST)) =>
            {
                Some(self.new_group())
            }
            None => None,
        };
        if let Some(id) = id {
            self.argument_groups.insert(n, id);
        }
        let mut p: Parts<'a> = self.vec();
        for &c in children {
            let x = match t.kind(c) {
                K::TYPE_ARGUMENT_LIST => self.type_list(c),
                K::VALUE_ARGUMENT_LIST => {
                    let mut doc = self.arguments(c, id, false);
                    let forced = self.forces_break(c);
                    if let Some(id) = id {
                        let w = if doc.width == HAS_LINE_BREAK
                            || p.iter().any(|x| x.width == HAS_LINE_BREAK)
                        {
                            UNBOUNDED
                        } else {
                            doc.width + p.iter().map(|x| x.width).sum::<i32>()
                        };
                        doc = self.wide_arguments(doc, id, is_call.then_some(n), nested, values, w);
                    }
                    let params = self.body_params;
                    let doc = self.body_measured(doc, if forced { None } else { params }, "(");
                    if forced {
                        let m = self.first_line_measured(d.text("("), params);
                        d.cat(&[m, doc])
                    } else {
                        doc
                    }
                }
                K::LAMBDA_ARGUMENT => {
                    let mut it = t.sig(c);
                    let l = it.next().unwrap();
                    debug_assert!(it.next().is_none());
                    let mw = if id.is_none() {
                        self.measured_with
                    } else {
                        None
                    };
                    let doc = self.trailing_lambda(l, id, mw, lambda_id);
                    let params = if id.is_none() { self.body_params } else { None };
                    let doc = self.body_measured(doc, params, "{");
                    d.cat(&[space(), doc])
                }
                _ => {
                    ensure(p.is_empty())?;
                    self.element(c)
                }
            };
            p.push(x);
        }
        Ok(d.slice(p.into_bump_slice()))
    }
    pub fn arguments(&mut self, n: N, id: Option<GroupId>, last: bool) -> DocRef<'a> {
        let force = self.forces_break(n);
        let list = self.measured(None, None, |b| {
            b.comma_list(
                n,
                |k| k == K::VALUE_ARGUMENT,
                |b, i| b.argument(i),
                force,
                id,
                (K::LPAR, K::RPAR),
                last,
                None,
            )
        });
        match list.kind {
            DocKind::Group(g) if !g.force && self.forces_break(n) => {
                self.docs.grouped(g.force(true))
            }
            _ => list,
        }
    }
    fn body_measured(&mut self, doc: DocRef<'a>, params: Option<N>, opening: &str) -> DocRef<'a> {
        let Some(id) = self.group_of(params) else {
            return doc;
        };
        let d = self.docs;
        let long = if opening == "{" && doc.hard {
            self.too_wide
        } else {
            d.flat(doc)
        };
        d.if_group_broken(
            id,
            doc,
            doc,
            Some(d.short(SHORT_SIGNATURE - opening.len() as i32, doc, long, true)),
        )
    }
    pub fn first_line_measured(&mut self, first: DocRef<'a>, params: Option<N>) -> DocRef<'a> {
        let Some(id) = self.group_of(params) else {
            return empty();
        };
        let d = self.docs;
        d.if_group_broken(
            id,
            empty(),
            empty(),
            Some(d.cat(&[
                d.flat(first),
                d.short(SHORT_SIGNATURE, hard(), self.too_wide, true),
            ])),
        )
    }
    fn wide_arguments(
        &self,
        doc: DocRef<'a>,
        id: GroupId,
        call: Option<N>,
        nested: bool,
        values: usize,
        width: i32,
    ) -> DocRef<'a> {
        let d = self.docs;
        if nested && width > NESTED_CALL {
            let doc = d.break_group(doc, id);
            match call
                .and_then(|c| self.wrapped_call(c))
                .and_then(|w| self.argument_groups.get(&w))
            {
                Some(&w) => d.break_group(doc, w),
                None => doc,
            }
        } else if call.is_some() && values >= 2 && width > SHORT_SIGNATURE {
            d.break_group(doc, id)
        } else {
            doc
        }
    }
    fn holds_multi(&self, n: N) -> bool {
        let t = self.syntax;
        match t.kind(n) {
            K::LAMBDA_EXPRESSION | K::OBJECT_LITERAL | K::STRING_TEMPLATE => false,
            K::CALL_EXPRESSION if t.values(n).nth(1).is_some() => true,
            _ => t.kids(n).any(|c| self.holds_multi(c)),
        }
    }
    fn wrapped_call(&self, call: N) -> Option<N> {
        let t = self.syntax;
        let mut v = t.values(call);
        let one = v.next()?;
        if v.next().is_some() {
            return None;
        }
        let w = t.expr(one).filter(|&e| t.kind(e) == K::CALL_EXPRESSION)?;
        let is_call = |a: N| {
            t.expr(a).is_some_and(|e| {
                t.kind(e) == K::CALL_EXPRESSION
                    || (is_qualified(t.kind(e)) && t.is(t.selector(e), K::CALL_EXPRESSION))
            })
        };
        (t.values(w).nth(1).is_some() && t.values(w).any(is_call)).then_some(w)
    }

    pub fn comma_list(
        &mut self,
        n: N,
        is_item: fn(K) -> bool,
        mut item: impl FnMut(&mut Self, N) -> DocRef<'a>,
        force: bool,
        id: Option<GroupId>,
        (open, close): (K, K),
        last: bool,
        keyword: Option<K>,
    ) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        let all = self.sigs(n);
        if keyword.is_some_and(|k| t.kind(all[0]) != k) {
            return self.verbatim(n);
        }
        let ls = keyword.is_some() as usize;
        let mut cs = ls;
        if keyword.is_some() {
            while cs < all.len() && t.is_cmt(all[cs]) {
                cs += 1
            }
        }
        let (leading, children) = (&all[ls..cs], &all[cs..]);
        if children.first().is_none_or(|&c| t.kind(c) != open)
            || t.kind(*children.last().unwrap()) != close
        {
            return self.verbatim(n);
        }
        let inner = &children[1..children.len() - 1];
        let mut size = 0;
        for &c in inner {
            let k = t.kind(c);
            if is_comment(k) {
                continue;
            }
            if !(if size % 2 == 0 {
                is_item(k)
            } else {
                k == K::COMMA
            }) {
                return self.verbatim(n);
            }
            size += 1;
        }
        let (os, cl) = match open {
            K::LPAR => ("(", ")"),
            K::LT => ("<", ">"),
            _ => ("[", "]"),
        };
        if size == 0 {
            return if inner.is_empty() && keyword.is_none() {
                d.text(match open {
                    K::LPAR => "()",
                    K::LT => "<>",
                    _ => "[]",
                })
            } else {
                self.verbatim(n)
            };
        }
        let mut p: Parts<'a> = ArenaVec::with_capacity_in(inner.len() * 2 + 1, d.0);
        let mut pending: Option<DocRef<'a>> = Some(soft());
        let (mut nl, mut breaks, mut item_end) = (false, force, 0);
        let last_item = inner.iter().rposition(|&c| is_item(t.kind(c))).unwrap();
        macro_rules! line_break {
            () => {
                match pending.take() {
                    Some(x) => p.push(x),
                    None => {
                        if nl {
                            p.push(hard())
                        }
                    }
                }
                nl = false;
            };
        }
        for (i, &c) in inner.iter().enumerate() {
            let k = t.kind(c);
            if is_item(k) {
                line_break!();
                let x = item(self, c);
                p.push(x);
                item_end = p.len();
                if t.ends_with_line_comment(c) {
                    nl = true;
                    breaks = true
                }
            } else if k == K::COMMA {
                if i > last_item {
                    continue;
                }
                if nl {
                    p.push(hard())
                }
                p.push(d.text(","));
                pending = Some(line());
                nl = false;
            } else if t.leads_item(c)
                && inner[i + 1..]
                    .iter()
                    .find(|&&x| !t.leads_item(x))
                    .is_some_and(|&x| is_item(t.kind(x)))
            {
                line_break!();
                let x = self.comment(c);
                p.push(x);
                p.push(space());
            } else if t.nl_before(c) {
                p.push(pending.take().unwrap_or(hard()));
                let x = self.comment(c);
                p.push(x);
                nl = true;
                breaks = true;
            } else {
                p.push(space());
                let x = self.comment(c);
                p.push(x);
                if k == K::EOL_COMMENT || t.nl_after(c) {
                    nl = true;
                    breaks = true
                }
            }
        }
        if self.cfg.trailing_commas {
            p.insert(item_end, d.if_break(d.text(",")))
        }
        let body = d.cat(&[
            d.text(os),
            d.indent(self.cfg.indent, &[d.slice(p.into_bump_slice())]),
            soft(),
            d.text(cl),
        ]);
        let group = d.grouped(Group::new(body).force(breaks).id(id).last(last));
        if keyword.is_none() {
            return group;
        }
        let mut q = self.vec();
        q.push(d.text("context"));
        for &c in leading {
            q.push(space());
            let x = self.comment(c);
            q.push(x);
            q.push(if t.kind(c) == K::EOL_COMMENT || t.nl_after(c) {
                hard()
            } else {
                space()
            })
        }
        q.push(group);
        d.slice(q.into_bump_slice())
    }
    fn argument(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        or_verbatim!(self, n, {
            let mut p = self.vec();
            for c in t.sig(n) {
                let x = match t.kind(c) {
                    k if is_comment(k) => return Err(Unsupported),
                    K::VALUE_ARGUMENT_NAME => self.txt(c),
                    K::EQ => d.text(" = "),
                    K::MUL => d.text("*"),
                    _ => self.element(c),
                };
                p.push(x);
            }
            Ok(d.slice(p.into_bump_slice()))
        })
    }

    pub fn chain(
        &mut self,
        node: N,
        break_with: Option<GroupId>,
    ) -> LayoutResult<(DocRef<'a>, Option<GroupId>)> {
        let d = self.docs;
        let t = self.syntax;
        let cfg = self.cfg;
        let (mut links, mut heads, mut selectors): (Parts<'a>, Parts<'a>, ArenaVec<'a, N>) =
            (self.vec(), self.vec(), self.vec());
        let mut comments: ArenaVec<'a, &'a [N]> = self.vec();
        let mut safe = 0;
        let mut receiver = node;
        let mut suffix = String::new();
        loop {
            if let Some(o) = t.asserted_operand(receiver) {
                suffix.push_str("!!");
                receiver = o;
                continue;
            }
            if !is_qualified(t.kind(receiver)) {
                break;
            }
            let c = self.sigs(receiver);
            let oi = c
                .iter()
                .position(|&x| matches!(t.kind(x), K::DOT | K::SAFE_ACCESS | K::ERROR_SAFE_ACCESS))
                .ok_or(Unsupported)?;
            ensure(
                oi >= 1
                    && oi + 2 == c.len()
                    && !t.is_cmt(c[0])
                    && !t.is_cmt(c[oi + 1])
                    && c[1..oi].iter().all(|&x| t.is_cmt(x)),
            )?;
            let (op, sel) = (c[oi], c[oi + 1]);
            comments.push(&c[1..oi]);
            let sd = self.element(sel);
            let ot = self.txt(op);
            let link = if suffix.is_empty() {
                d.cat(&[ot, sd])
            } else {
                d.cat(&[ot, sd, d.owned(&suffix)])
            };
            links.push(link);
            heads.push(if t.kind(sel) == K::CALL_EXPRESSION {
                let h = self.call_head(sel);
                d.cat(&[ot, h])
            } else {
                link
            });
            suffix.clear();
            selectors.push(sel);
            if matches!(t.kind(op), K::SAFE_ACCESS | K::ERROR_SAFE_ACCESS) {
                safe += 1
            }
            receiver = c[0];
        }
        links.reverse();
        heads.reverse();
        selectors.reverse();
        comments.reverse();
        let links: &'a [DocRef<'a>] = links.into_bump_slice();
        let heads = d.slice(heads.into_bump_slice());
        let h = self.head(receiver)?;
        let plain = h.doc;
        let has_comments = comments.iter().any(|c| !c.is_empty());
        let (receiver_doc, commented): (DocRef<'a>, &'a [DocRef<'a>]) = if has_comments {
            let (leading, trailing) = self.placed_comments(&comments);
            (
                d.cat(&[plain, trailing[0]]),
                self.collect(
                    links
                        .iter()
                        .enumerate()
                        .map(|(i, l)| d.cat(&[leading[i], l, trailing[i + 1]])),
                ),
            )
        } else {
            (plain, links)
        };
        let rk = t.kind(receiver);
        let simple = !has_comments
            && matches!(rk, K::REFERENCE_EXPRESSION | K::THIS_EXPRESSION)
            && !self.has_sibling_chain(node);
        let broken: &'a [DocRef<'a>] = self.collect(commented.iter().enumerate().map(|(i, l)| {
            let b = d.indent(cfg.indent, &[hard(), l]);
            if i == 0 && simple {
                d.short(
                    cfg.cont,
                    d.group(&[d.indent(cfg.indent, &[soft(), l])]),
                    b,
                    false,
                )
            } else {
                b
            }
        }));
        let condition = self.is_condition(node);
        let counts = rk == K::CALL_EXPRESSION
            && !condition
            && ((!links.iter().any(|l| l.hard)
                && !selectors.iter().any(|&s| self.holds_short_script_chain(s)))
                || selectors.iter().any(|&s| t.long_lambda_call(s)));
        let flat_links = d.slice(links);
        let very_short = counts
            && selectors.len() == 1
            && plain.width != HAS_LINE_BREAK
            && flat_links.width != HAS_LINE_BREAK
            && plain.width + flat_links.width <= VERY_SHORT;
        let receiver_calls = (counts && !very_short) as usize;
        let is_call = |&s: &N| t.kind(s) == K::CALL_EXPRESSION;
        let link_calls = selectors.iter().filter(|s| is_call(s)).count();
        if very_short && link_calls == 1 && !t.script && !self.in_template {
            self.very_short_chains.insert(node);
        }
        let by_links = !condition
            && selectors.iter().position(is_call).is_some_and(|f| {
                selectors.len() >= 3 || selectors[f + 1..].iter().any(|s| !is_call(s))
            });
        let by_count = link_calls + receiver_calls >= 2 || safe >= 2 || by_links;
        let short_script = by_count
            && link_calls <= 2
            && !has_comments
            && t.script
            && !links[..links.len() - 1].iter().any(|l| l.hard);
        if short_script {
            self.short_script_chains.insert(node);
        }
        let always = (by_count && !short_script && !self.in_template) || has_comments;
        let exact = d.short(SHORT_SIGNATURE, empty(), self.too_wide, true);
        let measure = if short_script {
            let f = self.chain_first_line(links, *selectors.last().unwrap());
            d.cat(&[f, exact])
        } else {
            heads
        };
        let broken = d.slice(broken);
        let tail0 = if always {
            broken
        } else {
            d.fits_with(measure, flat_links, broken, break_with, false)
        };
        let on_lines = || {
            let mut p = self.vec();
            for l in commented {
                p.push(hard());
                p.push(*l)
            }
            d.slice(p.into_bump_slice())
        };
        let tail = match h.brace {
            None => tail0,
            Some(b) => d.if_group_broken(b, on_lines(), tail0, Some(tail0)),
        };
        let aligned = match h.args {
            None => tail,
            Some(a) => d.if_group_broken(a, on_lines(), tail, Some(tail)),
        };
        let spans =
            h.brace.is_some() && receiver_doc.hard && (always || self.body_owner_is_fun(node));
        let measured = if spans {
            match self.body_group() {
                None => empty(),
                Some(g) => d.if_group_broken(
                    g,
                    empty(),
                    empty(),
                    Some(d.short_first(SHORT_SIGNATURE, receiver_doc)),
                ),
            }
        } else if always {
            let p = self.body_params;
            self.first_line_measured(receiver_doc, p)
        } else {
            self.chain_body_measured(node, receiver_doc, measure)
        };
        let arg_count = if rk == K::CALL_EXPRESSION {
            t.values(receiver).count() + t.lambda_args(receiver).count()
        } else {
            0
        };
        let fitted = match h.args {
            Some(a) if arg_count >= 2 => {
                let wide = d.fits(
                    d.cat(&[receiver_doc, exact]),
                    receiver_doc,
                    d.break_group(receiver_doc, a),
                );
                if always {
                    wide
                } else {
                    d.fits_with(
                        d.cat(&[receiver_doc, measure]),
                        receiver_doc,
                        wide,
                        break_with,
                        false,
                    )
                }
            }
            _ => receiver_doc,
        };
        Ok((
            d.cat(&[measured, fitted, aligned]),
            h.args
                .or(h.brace.filter(|_| always || break_with.is_some())),
        ))
    }
    pub fn placed_comments(&mut self, groups: &[&[N]]) -> (Vec<DocRef<'a>>, Vec<DocRef<'a>>) {
        let (mut leading, mut trailing) = (vec![], vec![]);
        for g in groups {
            let k = g.iter().position(|&c| self.nl_before(c)).unwrap_or(g.len());
            trailing.push(self.spaced_comments(&g[..k]));
            leading.push(self.comments_then(&g[k..], hard()));
        }
        trailing.push(empty());
        (leading, trailing)
    }
    fn chain_body_measured(
        &mut self,
        node: N,
        receiver: DocRef<'a>,
        measure: DocRef<'a>,
    ) -> DocRef<'a> {
        let d = self.docs;
        let Some(id) = self.body_group().filter(|_| self.body_owner_is_fun(node)) else {
            return empty();
        };
        let m = d.cat(&[receiver, d.short(SHORT_SIGNATURE, hard(), measure, true)]);
        d.if_group_broken(
            id,
            empty(),
            empty(),
            Some(d.fits(m, empty(), d.fits(receiver, self.too_wide, empty()))),
        )
    }
    fn body_owner_is_fun(&self, n: N) -> bool {
        let t = self.syntax;
        let mut c = n;
        while let Some(p) = t.parent(c).filter(|&p| t.wrapped_operand(p) == Some(c)) {
            c = p
        }
        t.parent_kind(c) == Some(K::FUN)
    }
    fn holds_short_script_chain(&self, s: N) -> bool {
        let r = self.syntax.all(s);
        self.short_script_chains.iter().any(|c| r.contains(c))
    }
    fn chain_first_line(&mut self, links: &'a [DocRef<'a>], last_sel: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        let (last, init) = links.split_last().unwrap();
        if !last.hard || t.kind(last_sel) != K::CALL_EXPRESSION {
            return d.slice(links);
        }
        let mut p = self.vec();
        p.extend_from_slice(init);
        let op = t
            .sig(t.parent(last_sel).unwrap())
            .filter(|&c| matches!(t.kind(c), K::DOT | K::SAFE_ACCESS | K::ERROR_SAFE_ACCESS))
            .last()
            .unwrap();
        p.push(self.txt(op));
        for c in t.sig(last_sel) {
            let x = match t.kind(c) {
                K::LAMBDA_ARGUMENT => break,
                K::TYPE_ARGUMENT_LIST => self.type_list(c),
                K::VALUE_ARGUMENT_LIST => {
                    if self.forces_break(c) {
                        d.text("(")
                    } else {
                        self.arguments(c, None, false)
                    }
                }
                _ => self.element(c),
            };
            p.push(x);
        }
        if t.has(last_sel, K::LAMBDA_ARGUMENT) {
            p.push(d.text(" {"))
        }
        d.slice(p.into_bump_slice())
    }
    pub fn aligned_after(
        &self,
        arguments: Option<GroupId>,
        aligned: &[DocRef<'a>],
        otherwise: DocRef<'a>,
    ) -> DocRef<'a> {
        let d = self.docs;
        let Some(a) = arguments else { return otherwise };
        let mut p = self.vec();
        for l in aligned {
            p.push(hard());
            p.push(*l)
        }
        d.if_group_broken(a, d.slice(p.into_bump_slice()), otherwise, Some(otherwise))
    }

    pub fn head(&mut self, n: N) -> LayoutResult<Head<'a>> {
        let d = self.docs;
        let t = self.syntax;
        if t.is_paren_logical(n) {
            let (doc, id) = self.parenthesized_logical(n, None)?;
            return Ok(Head {
                doc,
                args: Some(id),
                brace: None,
            });
        }
        if let Some(h) = self.suffixed_head(n)? {
            return Ok(h);
        }
        let id = self.new_group();
        Ok(match t.kind(n) {
            K::WHEN | K::TRY | K::IF | K::OBJECT_LITERAL => {
                let doc = self.element(n);
                if doc.ends_with_brace_line() {
                    Head {
                        doc: d.cat(&[doc, d.grouped(Group::new(empty()).force(true).id(Some(id)))]),
                        args: None,
                        brace: Some(id),
                    }
                } else {
                    Head::new(doc)
                }
            }
            K::LAMBDA_EXPRESSION => match self.lambda(n, None, None, Some(id)) {
                Ok(doc) => Head {
                    doc,
                    args: None,
                    brace: Some(id),
                },
                Err(_) => Head::new(self.verbatim(n)),
            },
            K::CALL_EXPRESSION => match t.sig(n).last().map(|l| t.kind(l)) {
                Some(K::VALUE_ARGUMENT_LIST) => match self.call(n, Some(id), None) {
                    Ok(doc) => Head {
                        doc,
                        args: Some(id),
                        brace: None,
                    },
                    Err(_) => Head::new(self.verbatim(n)),
                },
                Some(K::LAMBDA_ARGUMENT) => {
                    let args = if t.has(n, K::VALUE_ARGUMENT_LIST) {
                        Some(self.new_group())
                    } else {
                        None
                    };
                    match self.call(n, args, Some(id)) {
                        Ok(doc) => Head {
                            doc,
                            args: None,
                            brace: Some(id),
                        },
                        Err(_) => Head::new(self.verbatim(n)),
                    }
                }
                _ => Head::new(self.element(n)),
            },
            _ => Head::new(self.element(n)),
        })
    }
    fn suffixed_head(&mut self, n: N) -> LayoutResult<Option<Head<'a>>> {
        let d = self.docs;
        let t = self.syntax;
        let k = t.kind(n);
        if !matches!(
            k,
            K::POSTFIX_EXPRESSION | K::ARRAY_ACCESS_EXPRESSION | K::PARENTHESIZED
        ) {
            return Ok(None);
        }
        let c = self.sigs(n);
        if c.iter().any(|&x| t.is_cmt(x)) {
            return Ok(None);
        }
        let inner = match k {
            K::POSTFIX_EXPRESSION if c.len() == 2 && t.text(c[1]) == "!!" => c[0],
            K::ARRAY_ACCESS_EXPRESSION if c.len() == 2 && t.kind(c[1]) == K::INDICES => c[0],
            K::PARENTHESIZED if c.len() == 3 && !t.is_logical(c[1]) => c[1],
            _ => return Ok(None),
        };
        if !is_expr(t.kind(inner)) {
            return Ok(None);
        }
        let h = self.head(inner)?;
        let bracket = h.args.or(h.brace);
        Ok(Some(match k {
            K::POSTFIX_EXPRESSION => Head {
                doc: d.cat(&[h.doc, d.text("!!")]),
                args: None,
                brace: bracket,
            },
            K::PARENTHESIZED if bracket.is_none() => {
                let id = self.new_group();
                let doc = self.parenthesized(n, id)?;
                Head {
                    doc,
                    args: Some(id),
                    brace: None,
                }
            }
            K::PARENTHESIZED => Head {
                doc: d.cat(&[d.text("("), h.doc, d.text(")")]),
                args: None,
                brace: bracket,
            },
            _ => {
                let iid = self.new_group();
                let ind = self.brackets(c[1], Some(iid));
                match bracket {
                    Some(b) if matches!(ind.kind, DocKind::Group(g) if g.id == Some(iid)) => {
                        let id = self.new_group();
                        let m = d.if_group_broken(
                            iid,
                            empty(),
                            d.if_group_broken(
                                b,
                                d.grouped(Group::new(empty()).force(true).id(Some(id))),
                                empty(),
                                None,
                            ),
                            None,
                        );
                        Head {
                            doc: d.cat(&[h.doc, ind, m]),
                            args: None,
                            brace: Some(id),
                        }
                    }
                    _ => Head::new(d.cat(&[h.doc, ind])),
                }
            }
        }))
    }
    pub fn call_head(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        let mut p = self.vec();
        for c in t.sig(n) {
            let x = match t.kind(c) {
                K::VALUE_ARGUMENT_LIST | K::LAMBDA_ARGUMENT => break,
                K::TYPE_ARGUMENT_LIST => self.type_list(c),
                _ => self.element(c),
            };
            p.push(d.flat(x));
        }
        if t.has(n, K::VALUE_ARGUMENT_LIST) {
            p.push(d.text("("))
        } else if t.has(n, K::LAMBDA_ARGUMENT) {
            p.push(d.text(" {"))
        }
        d.slice(p.into_bump_slice())
    }
    fn lambda_parameters(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        if t.any_comment(n) {
            return self.verbatim(n);
        }
        let mut p = self.vec();
        for (i, x) in t.of(n, K::VALUE_PARAMETER).enumerate() {
            if i > 0 {
                p.push(d.text(", "))
            }
            let x = self.lambda_parameter(x);
            p.push(x)
        }
        d.flat(d.slice(p.into_bump_slice()))
    }
    pub fn lambda_parameter(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        let Some(ds) = t.find(n, K::DESTRUCTURING_DECLARATION) else {
            return self.parameter(n);
        };
        let ty = t.find(n, K::TYPE_REFERENCE);
        let entries: Vec<String> = t
            .of(ds, K::DESTRUCTURING_DECLARATION_ENTRY)
            .map(|e| collapse(t.text(e)))
            .collect();
        if !t.parenthesized_names(ds)
            || t.any_comment(ds)
            || entries.iter().any(|e| e.contains(':'))
            || t.sig(n).count() != if ty.is_some() { 3 } else { 1 }
        {
            return self.verbatim(n);
        }
        let names = d.owned(&format!("({})", entries.join(", ")));
        match ty {
            None => names,
            Some(ty) => {
                let x = self.type_reference(ty);
                d.cat(&[names, d.text(": "), x])
            }
        }
    }
    pub fn trailing_lambda(
        &mut self,
        n: N,
        break_with: Option<GroupId>,
        measured_with: Option<GroupId>,
        id: Option<GroupId>,
    ) -> DocRef<'a> {
        or_verbatim!(self, n, {
            match self.kind(n) {
                K::LAMBDA_EXPRESSION => self.lambda(n, break_with, measured_with, id),
                K::LABELED_EXPRESSION => self.labeled(n, break_with, measured_with, id),
                K::ANNOTATED_EXPRESSION => self.annotated(n, id),
                _ => Ok(self.element(n)),
            }
        })
    }
    pub fn labeled(
        &mut self,
        n: N,
        break_with: Option<GroupId>,
        measured_with: Option<GroupId>,
        id: Option<GroupId>,
    ) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let c = self.sigs(n);
        ensure(c.len() == 2 && is_container(self.kind(c[0])))?;
        let label = self.txt(c[0]);
        if is_loop(self.kind(c[1])) {
            let x = self.element(c[1]);
            return Ok(d.cat(&[label, space(), x]));
        }
        ensure(self.kind(c[1]) == K::LAMBDA_EXPRESSION)?;
        let x = self.lambda(c[1], break_with, measured_with, id)?;
        Ok(d.cat(&[label, x]))
    }
    pub fn lambda_head(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        match self.param_list(self.literal(n)) {
            None => d.text("{"),
            Some(l) => {
                let x = self.lambda_parameters(l);
                d.cat(&[d.text("{ "), x, d.text(" ->")])
            }
        }
    }
    pub fn lambda(
        &mut self,
        n: N,
        break_with: Option<GroupId>,
        measured_with: Option<GroupId>,
        group: Option<GroupId>,
    ) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let lit = t.find(n, K::FUNCTION_LITERAL).ok_or(Unsupported)?;
        let c = self.sigs(lit);
        ensure(t.kind(c[0]) == K::LBRACE && t.kind(*c.last().unwrap()) == K::RBRACE)?;
        let mut header = self.vec();
        header.push(d.text("{"));
        let mut body = None;
        for &x in &c[1..c.len() - 1] {
            match t.kind(x) {
                K::VALUE_PARAMETER_LIST => {
                    header.push(space());
                    let y = self.lambda_parameters(x);
                    header.push(y)
                }
                K::ARROW => header.push(d.text(" ->")),
                K::BLOCK => body = Some(x),
                _ => return Err(Unsupported),
            }
        }
        let bc: &'a [N] = body.map_or(&[], |b| self.list(b));
        let opening = if body.is_some_and(|b| !t.nl_before(b)) {
            self.opening_comment(bc)
        } else {
            &[]
        };
        for &x in opening {
            if t.is_cmt(x) {
                header.push(space());
                let y = self.comment(x);
                header.push(y)
            }
        }
        let id = match group {
            Some(g) => g,
            None => self.new_group(),
        };
        let rest = &bc[opening.len()..];
        let single = {
            let mut it = rest
                .iter()
                .copied()
                .filter(|&x| !is_ws(t.kind(x)) && !t.empty(x));
            let a = it.next();
            if it.next().is_some() { None } else { a }
        };
        let action = single.is_some_and(|s| is_expr(t.kind(s)))
            && t.is_action(single, &t.parameter_names(lit));
        let stmts = self.measured(break_with.or(measured_with), None, |b| {
            b.members(
                rest,
                |b, s| {
                    Ok(if Some(s) == single && b.is_logical(s) {
                        or_verbatim!(b, s, {
                            b.logical(
                                s,
                                Logical {
                                    break_with: Some(id),
                                    ..Default::default()
                                },
                            )
                        })
                    } else {
                        b.element(s)
                    })
                },
                |_, _| false,
                false,
            )
        })?;
        let headers = header.len();
        let head = d.slice(header.into_bump_slice());
        if stmts.is_empty() {
            return Ok(if !opening.is_empty() {
                let x = d.cat(&[head, hard(), d.text("}")]);
                if group.is_some() {
                    d.grouped(Group::new(x).force(true).id(group))
                } else {
                    x
                }
            } else if headers == 1 {
                d.text("{}")
            } else {
                d.cat(&[head, d.text(" }")])
            });
        }
        let body_line = match (break_with, measured_with) {
            (Some(b), _) => d.if_group_broken(
                b,
                hard(),
                line(),
                if single.is_some() && !action && t.trailing_lambda_of_one_arg(n) {
                    Some(line())
                } else {
                    None
                },
            ),
            (None, Some(m)) => d.if_group_broken(m, line(), line(), None),
            _ => line(),
        };
        let value_argument = t.parent_kind(n) == Some(K::VALUE_ARGUMENT);
        let force = (action && !value_argument)
            || !opening.is_empty()
            || bc.iter().any(|&x| t.ends_with_line_comment(x))
            || bc
                .iter()
                .find(|&&x| !is_ws(t.kind(x)))
                .is_some_and(|&x| t.is_cmt(x));
        let s = d.slice(stmts.into_bump_slice());
        Ok(d.grouped(
            Group::new(d.cat(&[
                head,
                d.indent(self.cfg.indent, &[body_line, s]),
                body_line,
                d.text("}"),
            ]))
            .force(force)
            .id(Some(id))
            .with(break_with),
        ))
    }
    pub fn double_colon(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let mut p = self.vec();
        for c in self.syntax.sig(n) {
            let x = match self.kind(c) {
                K::COLONCOLON | K::QUEST | K::CLASS_KEYWORD => self.txt(c),
                k if is_expr(k) => self.element(c),
                _ => return Err(Unsupported),
            };
            p.push(x);
        }
        Ok(d.slice(p.into_bump_slice()))
    }
    pub fn array_access(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let c = self.sigs(n);
        ensure(c.len() == 2 && is_expr(self.kind(c[0])) && self.kind(c[1]) == K::INDICES)?;
        let (a, b) = (self.element(c[0]), self.brackets(c[1], None));
        Ok(self.docs.cat(&[a, b]))
    }
    pub fn brackets(&mut self, n: N, id: Option<GroupId>) -> DocRef<'a> {
        self.measured(None, None, |b| {
            b.comma_list(
                n,
                is_expr,
                |b, i| b.element(i),
                false,
                id,
                (K::LBRACKET, K::RBRACKET),
                false,
                None,
            )
        })
    }
    pub fn super_expression(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let mut p = self.vec();
        for c in self.syntax.sig(n) {
            let x = match self.kind(c) {
                k if is_comment(k) => return Err(Unsupported),
                K::TYPE_REFERENCE => self.type_reference(c),
                _ => self.txt(c),
            };
            p.push(x)
        }
        Ok(self.docs.slice(p.into_bump_slice()))
    }
    fn is_operator_expression(&self, n: N) -> bool {
        match self.kind(n) {
            K::BINARY_EXPRESSION => !is_assign_op(self.op_token(n)),
            K::PREFIX_EXPRESSION | K::IS_EXPRESSION | K::BINARY_WITH_TYPE => true,
            _ => false,
        }
    }
    fn has_sibling_chain(&self, n: N) -> bool {
        let t = self.syntax;
        let (mut logical, mut p) = (None, t.parent(n));
        while let Some(x) =
            p.filter(|&x| self.is_operator_expression(x) || t.kind(x) == K::PARENTHESIZED)
        {
            if t.is_logical(x) {
                logical = p
            }
            p = t.parent(x)
        }
        self.chain_operands(logical) >= 2
    }
    fn chain_operands(&self, n: Option<N>) -> i32 {
        let Some(n) = n else { return 0 };
        let t = self.syntax;
        if t.is_logical(n) {
            return self.chain_operands(t.left(n)) + self.chain_operands(t.right(n));
        }
        if t.kind(n) == K::PARENTHESIZED {
            return self.chain_operands(t.expr(n));
        }
        self.starts_with_chain(Some(n)) as i32
    }
    fn starts_with_chain(&self, n: Option<N>) -> bool {
        let Some(n) = n else { return false };
        let t = self.syntax;
        match t.kind(n) {
            K::DOT_QUALIFIED_EXPRESSION | K::SAFE_ACCESS_EXPRESSION => true,
            K::BINARY_EXPRESSION => self.starts_with_chain(t.left(n)),
            K::IS_EXPRESSION | K::BINARY_WITH_TYPE => self.starts_with_chain(t.expr(n)),
            K::PREFIX_EXPRESSION | K::POSTFIX_EXPRESSION => self.starts_with_chain(t.unary_base(n)),
            _ => false,
        }
    }
    fn is_condition(&self, n: N) -> bool {
        let t = self.syntax;
        let mut c = n;
        let mut p = t.parent(n);
        while let Some(x) =
            p.filter(|&x| self.is_operator_expression(x) || t.kind(x) == K::PARENTHESIZED)
        {
            c = x;
            p = t.parent(x)
        }
        p.is_some_and(|x| match t.kind(x) {
            K::CONDITION | K::WHEN_CONDITION_EXPRESSION => true,
            K::WHEN => t.expr(x) == Some(c),
            _ => false,
        })
    }
}
