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

#[derive(Clone, Copy)]
pub struct CommaList<'a> {
    pub brackets: (K, K),
    pub is_item: fn(K) -> bool,
    pub force: bool,
    pub id: Option<GroupId>,
    pub last: bool,
    pub prefix: Option<DocRef<'a>>,
}
impl CommaList<'_> {
    pub fn new(open: K, close: K, is_item: fn(K) -> bool) -> Self {
        CommaList {
            brackets: (open, close),
            is_item,
            force: false,
            id: None,
            last: false,
            prefix: None,
        }
    }
}
struct ItemLines<'a> {
    parts: Parts<'a>,
    separator: Option<DocRef<'a>>,
    prefix: Option<DocRef<'a>>,
    line_ended: bool,
    breaks: bool,
}
impl ItemLines<'_> {
    fn start(&mut self) {
        match self.separator.take() {
            Some(x) => self.parts.push(x),
            None if self.line_ended => self.parts.push(hard()),
            None => {}
        }
        self.parts.extend(self.prefix.take());
        self.line_ended = false
    }
    fn end(&mut self) {
        self.line_ended = true;
        self.breaks = true
    }
}
fn bracket(k: K) -> &'static str {
    match k {
        K::LPAR => "(",
        K::RPAR => ")",
        K::LT => "<",
        K::GT => ">",
        K::LBRACKET => "[",
        _ => "]",
    }
}

struct Chain<'a> {
    receiver: N,
    links: &'a [DocRef<'a>],
    heads: DocRef<'a>,
    selectors: Vec<N>,
    comments: Vec<&'a [N]>,
    safe_accesses: usize,
}
impl Chain<'_> {
    fn has_comments(&self) -> bool {
        self.comments.iter().any(|c| !c.is_empty())
    }
}
struct ChainShape {
    short_script: bool,
    always: bool,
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
                CommaList {
                    force,
                    id,
                    last,
                    ..CommaList::new(K::LPAR, K::RPAR, |k| k == K::VALUE_ARGUMENT)
                },
                |b, i| b.argument(i),
            )
        });
        match list.kind {
            DocKind::Group(g) if !g.force && self.forces_break(n) => {
                self.docs.grouped(g.force(true))
            }
            _ => list,
        }
    }
    pub fn short_line(&self) -> DocRef<'a> {
        self.docs
            .short(SHORT_SIGNATURE, empty(), self.too_wide, true)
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
        list: CommaList<'a>,
        item: impl FnMut(&mut Self, N) -> DocRef<'a>,
    ) -> DocRef<'a> {
        let t = self.syntax;
        let children = self.sigs(n);
        let (open, close) = list.brackets;
        if matches!(*children, [a, b] if t.kind(a) == open && t.kind(b) == close) {
            return self.docs.join(&[bracket(open), bracket(close)]);
        }
        match self.bracketed_items(children, list, item) {
            Some(x) => x,
            None => self.verbatim(n),
        }
    }
    pub fn bracketed_items(
        &mut self,
        children: &[N],
        list: CommaList<'a>,
        item: impl FnMut(&mut Self, N) -> DocRef<'a>,
    ) -> Option<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let (open, close) = list.brackets;
        let [first, inner @ .., last] = children else {
            return None;
        };
        let mut code = inner.iter().filter(|&&c| !t.is_cmt(c)).peekable();
        code.peek()?;
        let alternates = code.enumerate().all(|(i, &c)| {
            if i % 2 == 0 {
                (list.is_item)(t.kind(c))
            } else {
                t.kind(c) == K::COMMA
            }
        });
        if t.kind(*first) != open || t.kind(*last) != close || !alternates {
            return None;
        }
        let (items, breaks) = self.comma_items(inner, &list, item);
        let body = d.cat(&[
            d.text(bracket(open)),
            d.indent(self.cfg.indent, &[items]),
            soft(),
            d.text(bracket(close)),
        ]);
        Some(
            d.grouped(
                Group::new(body)
                    .force(list.force || breaks)
                    .id(list.id)
                    .last(list.last),
            ),
        )
    }
    fn comma_items(
        &mut self,
        inner: &[N],
        list: &CommaList<'a>,
        mut item: impl FnMut(&mut Self, N) -> DocRef<'a>,
    ) -> (DocRef<'a>, bool) {
        let d = self.docs;
        let t = self.syntax;
        let mut lines = ItemLines {
            parts: ArenaVec::with_capacity_in(inner.len() * 2 + 1, d.0),
            separator: Some(soft()),
            prefix: list.prefix,
            line_ended: false,
            breaks: false,
        };
        let is_item = list.is_item;
        let mut item_end = 0;
        let last_item = inner.iter().rposition(|&c| is_item(t.kind(c))).unwrap();
        for (i, &c) in inner.iter().enumerate() {
            let k = t.kind(c);
            if is_item(k) {
                lines.start();
                lines.parts.push(item(self, c));
                item_end = lines.parts.len();
                if t.ends_with_line_comment(c) {
                    lines.end()
                }
            } else if k == K::COMMA {
                if i > last_item {
                    continue;
                }
                if lines.line_ended {
                    lines.parts.push(hard())
                }
                lines.parts.push(d.text(","));
                lines.separator = Some(line());
                lines.line_ended = false;
            } else if t.leads_item(c)
                && inner[i + 1..]
                    .iter()
                    .find(|&&x| !t.leads_item(x))
                    .is_some_and(|&x| is_item(t.kind(x)))
            {
                lines.start();
                lines.parts.push(self.comment(c));
                lines.parts.push(space());
            } else if t.nl_before(c) {
                let separator = lines.separator.take();
                lines.parts.push(separator.unwrap_or(hard()));
                lines.parts.push(self.comment(c));
                lines.end()
            } else {
                lines
                    .parts
                    .push(if lines.line_ended { hard() } else { space() });
                lines.parts.push(self.comment(c));
                let rest = &inner[i + 1..];
                let more = rest.iter().any(|&x| t.kind(x) != K::COMMA);
                let separated = i < last_item && t.is(rest.first().copied(), K::COMMA);
                let ends = t.nl_after(c) || (k == K::DOC_COMMENT && !separated);
                if k == K::EOL_COMMENT || (more && ends) {
                    lines.end()
                }
            }
        }
        if self.cfg.trailing_commas && !t.ends_with_line_comment(inner[last_item]) {
            lines.parts.insert(item_end, d.if_break(d.text(",")))
        }
        (d.slice(lines.parts.into_bump_slice()), lines.breaks)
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
        let chain = self.chain_links(node)?;
        let head = self.head(chain.receiver)?;
        let shape = self.chain_shape(node, &chain, head.doc);
        let (receiver, commented) = self.commented_links(&chain, head.doc);
        let measure = if shape.short_script {
            let first_line = self.chain_first_line(chain.links, *chain.selectors.last().unwrap());
            d.cat(&[first_line, self.short_line()])
        } else {
            chain.heads
        };
        let broken = self.broken_links(node, &chain, commented);
        let tail = if shape.always {
            broken
        } else {
            d.fits_with(measure, d.slice(chain.links), broken, break_with, false)
        };
        let tail = self.aligned_after(head.brace, commented, tail);
        let tail = self.aligned_after(head.args, commented, tail);
        let spans =
            head.brace.is_some() && receiver.hard && (shape.always || self.body_owner_is_fun(node));
        let measured = if spans {
            match self.body_group() {
                None => empty(),
                Some(g) => d.if_group_broken(
                    g,
                    empty(),
                    empty(),
                    Some(d.short_first(SHORT_SIGNATURE, receiver)),
                ),
            }
        } else if shape.always {
            self.first_line_measured(receiver, self.body_params)
        } else {
            self.chain_body_measured(node, receiver, measure)
        };
        let fitted = match head.args {
            Some(a) if self.argument_count(chain.receiver) >= 2 => {
                let wide = d.fits(
                    d.cat(&[receiver, self.short_line()]),
                    receiver,
                    d.break_group(receiver, a),
                );
                if shape.always {
                    wide
                } else {
                    let line = d.cat(&[receiver, measure]);
                    d.fits_with(line, receiver, wide, break_with, false)
                }
            }
            _ => receiver,
        };
        let follows_brace = shape.always || break_with.is_some();
        Ok((
            d.cat(&[measured, fitted, tail]),
            head.args.or(head.brace.filter(|_| follows_brace)),
        ))
    }
    fn chain_links(&mut self, node: N) -> LayoutResult<Chain<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let (mut links, mut heads) = (self.vec(), self.vec());
        let (mut selectors, mut comments) = (vec![], vec![]);
        let mut safe_accesses = 0;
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
            let is_access = |k: K| matches!(k, K::DOT | K::SAFE_ACCESS | K::ERROR_SAFE_ACCESS);
            let o = c
                .iter()
                .position(|&x| is_access(t.kind(x)))
                .ok_or(Unsupported)?;
            ensure(
                o >= 1
                    && o + 2 == c.len()
                    && !t.is_cmt(c[0])
                    && !t.is_cmt(c[o + 1])
                    && c[1..o].iter().all(|&x| t.is_cmt(x)),
            )?;
            let (operator, selector) = (self.txt(c[o]), c[o + 1]);
            let selected = self.element(selector);
            let link = if suffix.is_empty() {
                d.cat(&[operator, selected])
            } else {
                d.cat(&[operator, selected, d.owned(&suffix)])
            };
            links.push(link);
            heads.push(if t.kind(selector) == K::CALL_EXPRESSION {
                d.cat(&[operator, self.call_head(selector)])
            } else {
                link
            });
            suffix.clear();
            selectors.push(selector);
            comments.push(&c[1..o]);
            if t.kind(c[o]) != K::DOT {
                safe_accesses += 1
            }
            receiver = c[0];
        }
        links.reverse();
        heads.reverse();
        selectors.reverse();
        comments.reverse();
        Ok(Chain {
            receiver,
            links: links.into_bump_slice(),
            heads: d.slice(heads.into_bump_slice()),
            selectors,
            comments,
            safe_accesses,
        })
    }
    fn chain_shape(&mut self, node: N, chain: &Chain<'a>, receiver: DocRef<'a>) -> ChainShape {
        let t = self.syntax;
        let selectors = &chain.selectors;
        let is_call = |&s: &N| t.kind(s) == K::CALL_EXPRESSION;
        let condition = self.is_condition(node);
        let receiver_counts = is_call(&chain.receiver)
            && !condition
            && ((!chain.links.iter().any(|l| l.hard)
                && !selectors.iter().any(|&s| self.holds_short_script_chain(s)))
                || selectors.iter().any(|&s| t.long_lambda_call(s)));
        let first_link = chain.links[0].width;
        let very_short = receiver_counts
            && selectors.len() == 1
            && receiver.width != HAS_LINE_BREAK
            && first_link != HAS_LINE_BREAK
            && receiver.width + first_link <= VERY_SHORT;
        let link_calls = selectors.iter().filter(|s| is_call(s)).count();
        if very_short && link_calls == 1 && !t.script && !self.in_template {
            self.very_short_chains.insert(node);
        }
        let by_links = !condition
            && selectors.iter().position(is_call).is_some_and(|f| {
                selectors.len() >= 3 || selectors[f + 1..].iter().any(|s| !is_call(s))
            });
        let calls = link_calls + (receiver_counts && !very_short) as usize;
        let by_count = calls >= 2 || chain.safe_accesses >= 2 || by_links;
        let has_comments = chain.has_comments();
        let short_script = by_count
            && link_calls <= 2
            && !has_comments
            && t.script
            && !chain.links[..chain.links.len() - 1].iter().any(|l| l.hard);
        if short_script {
            self.short_script_chains.insert(node);
        }
        ChainShape {
            short_script,
            always: (by_count && !short_script && !self.in_template) || has_comments,
        }
    }
    fn commented_links(
        &mut self,
        chain: &Chain<'a>,
        receiver: DocRef<'a>,
    ) -> (DocRef<'a>, &'a [DocRef<'a>]) {
        if !chain.has_comments() {
            return (receiver, chain.links);
        }
        let d = self.docs;
        let (leading, trailing) = self.placed_comments(&chain.comments);
        let links = chain.links.iter().enumerate();
        (
            d.cat(&[receiver, trailing[0]]),
            self.collect(links.map(|(i, l)| d.cat(&[leading[i], l, trailing[i + 1]]))),
        )
    }
    fn broken_links(&self, node: N, chain: &Chain<'a>, commented: &'a [DocRef<'a>]) -> DocRef<'a> {
        let d = self.docs;
        let indent = self.cfg.indent;
        let simple_receiver = !chain.has_comments()
            && matches!(
                self.kind(chain.receiver),
                K::REFERENCE_EXPRESSION | K::THIS_EXPRESSION
            )
            && !self.has_sibling_chain(node);
        d.slice(self.collect(commented.iter().enumerate().map(|(i, l)| {
            let own_line = d.indent(indent, &[hard(), l]);
            if i == 0 && simple_receiver {
                let same_line = d.group(&[d.indent(indent, &[soft(), l])]);
                d.short(self.cfg.cont, same_line, own_line, false)
            } else {
                own_line
            }
        })))
    }
    fn argument_count(&self, n: N) -> usize {
        if self.kind(n) == K::CALL_EXPRESSION {
            self.values(n).count() + self.lambda_args(n).count()
        } else {
            0
        }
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
        ensure(!t.ends_with_line_comment(n))?;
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
        let declaration_comment = bc
            .iter()
            .find(|&&x| !is_ws(t.kind(x)))
            .filter(|&&x| is_decl(t.kind(x)))
            .and_then(|&x| t.first(x))
            .filter(|&x| t.kind(x) == K::EOL_COMMENT && !t.starts_line(x));
        self.claimed.extend(declaration_comment);
        for &x in opening.iter().chain(declaration_comment.as_slice()) {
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
            || declaration_comment.is_some()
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
                CommaList {
                    id,
                    ..CommaList::new(K::LBRACKET, K::RBRACKET, is_expr)
                },
                |b, i| b.element(i),
            )
        })
    }
    pub fn super_expression(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let mut p = self.vec();
        for c in self.syntax.sig(n) {
            let x = match self.kind(c) {
                k if is_comment(k) => return Err(Unsupported),
                K::TYPE_REFERENCE => self.type_reference(c),
                _ => self.atom(c)?,
            };
            p.push(x)
        }
        Ok(self.docs.slice(p.into_bump_slice()))
    }
    pub fn is_operator_expression(&self, n: N) -> bool {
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
