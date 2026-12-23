use crate::{builder::*, doc::*, or_verbatim, tree::*};

struct Header<'a> {
    parts: Parts<'a>,
    space: bool,
    comment: bool,
}
impl<'a> Header<'a> {
    fn same_line(&self) -> LayoutResult<()> {
        ensure(!self.comment)
    }
    fn append(&mut self, d: DocRef<'a>, ends: bool) {
        self.parts.push(d);
        self.space = true;
        self.comment = ends
    }
    fn word(&mut self, d: DocRef<'a>, ends: bool) -> LayoutResult<()> {
        self.same_line()?;
        if self.space {
            self.parts.push(space())
        }
        self.append(d, ends);
        Ok(())
    }
    fn attach(&mut self, d: DocRef<'a>, ends: bool) -> LayoutResult<()> {
        self.same_line()?;
        self.append(d, ends);
        Ok(())
    }
    fn line(&mut self, d: DocRef<'a>, ends: bool) -> LayoutResult<()> {
        self.append(d, ends);
        Ok(())
    }
}

impl<'a> Layout<'a> {
    pub fn declaration(
        &mut self,
        node: N,
        own_line: bool,
        children: Option<&'a [N]>,
    ) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let sig: &'a [N] = match children {
            Some(c) => self.collect(
                c.iter()
                    .copied()
                    .filter(|&c| !is_ws(t.kind(c)) && !t.empty(c)),
            ),
            None => self.sigs(node),
        };
        let a = sig.iter().take_while(|&&c| t.is_cmt(c)).count();
        let mut z = sig.len();
        while z > a && t.is_cmt(sig[z - 1]) {
            z -= 1
        }
        let (leading, core, trailing) = (&sig[..a], &sig[a..z], &sig[z..]);
        let mods = core.iter().position(|&c| t.kind(c) == K::MODIFIER_LIST);
        let ends_ann = mods
            .and_then(|m| t.sig(core[m]).filter(|&c| !t.is_cmt(c)).last())
            .is_some_and(|c| matches!(t.kind(c), K::ANNOTATION_ENTRY | K::ANNOTATION));
        let after: &'a [N] = match mods {
            Some(m) if own_line => {
                let r = &core[m + 1..];
                &r[..r
                    .iter()
                    .take_while(|&&c| t.is_cmt(c) && (ends_ann || !t.inline_comment(c)))
                    .count()]
            }
            _ => &[],
        };
        ensure(
            !core.is_empty()
                && !core.iter().any(|&c| {
                    t.is_cmt(c)
                        && !t.inline_comment(c)
                        && !after.contains(&c)
                        && !t.precedes_accessor(c)
                        && !t.follows_equals(c)
                }),
        )?;
        let header_nodes: &'a [N] = if after.is_empty() {
            core
        } else {
            self.collect(core.iter().copied().filter(|c| !after.contains(c)))
        };
        let mark = if core.iter().any(|&c| t.kind(c) == K::TYPE_CONSTRAINT_LIST) {
            header_nodes
                .iter()
                .position(|&c| t.kind(c) != K::MODIFIER_LIST)
        } else {
            None
        };
        let mut h = Header {
            parts: self.vec(),
            space: false,
            comment: false,
        };
        for (i, &c) in header_nodes.iter().enumerate() {
            if Some(i) == mark {
                let m = self.header_mark(node);
                h.parts.push(d.mark(m))
            }
            self.emit(
                &mut h,
                c,
                if i > 0 {
                    Some(header_nodes[i - 1])
                } else {
                    None
                },
                own_line,
                after,
            )?;
        }
        if leading.is_empty() && trailing.is_empty() {
            return Ok(d.slice(h.parts.into_bump_slice()));
        }
        let mut p = self.vec();
        for &c in leading {
            let x = self.comment(c);
            p.push(x);
            p.push(if t.leads_item(c) && !own_line {
                space()
            } else {
                hard()
            })
        }
        p.extend_from_slice(&h.parts);
        for &c in trailing {
            if self.claimed.contains(&c) {
                continue;
            }
            p.push(if t.nl_before(c) { hard() } else { space() });
            let x = self.comment(c);
            p.push(x)
        }
        Ok(d.slice(p.into_bump_slice()))
    }

    fn emit(
        &mut self,
        h: &mut Header<'a>,
        n: N,
        previous: Option<N>,
        own_line: bool,
        after: &'a [N],
    ) -> LayoutResult<()> {
        let d = self.docs;
        let t = self.syntax;
        let cfg = self.cfg;
        let k = t.kind(n);
        let parent = t.parent(n);
        let pk = parent.map(|p| t.kind(p));
        let e = t.ends_with_line_comment(n);
        match k {
            _ if is_comment(k) => {
                let c = self.comment(n);
                if t.nl_before(n) && t.follows_equals(n) {
                    h.line(d.indent(cfg.cont, &[hard(), c]), e)
                } else if t.nl_before(n) && t.precedes_accessor(n) {
                    h.line(d.indent(cfg.indent, &[hard(), c]), e)
                } else {
                    h.word(c, e)
                }
            }
            K::MODIFIER_LIST => {
                let l: &'a [N] = if after.is_empty() {
                    self.list(n)
                } else {
                    self.collect(t.kids(n).chain(after.iter().copied()))
                };
                let m = self.modifier_parts(l, own_line)?;
                h.parts.push(m);
                h.space = false;
                Ok(())
            }
            K::TYPE_PARAMETER_LIST => {
                let x = self.type_list(n);
                if t.is(previous, K::IDENTIFIER) {
                    h.attach(x, e)
                } else {
                    h.word(x, e)
                }
            }
            K::VALUE_PARAMETER_LIST => {
                let x = self.parameters(n);
                h.attach(x, e)
            }
            K::INITIALIZER_LIST => {
                let a = t
                    .find(n, K::SUPER_TYPE_CALL_ENTRY)
                    .and_then(|c| t.arg_list(c))
                    .ok_or(Unsupported)?;
                let x = self.arguments(a, None, false);
                h.attach(x, e)
            }
            K::PRIMARY_CONSTRUCTOR => match t.first(n) {
                Some(f) if t.kind(f) == K::VALUE_PARAMETER_LIST => {
                    let x = self.parameters(f);
                    h.attach(x, e)
                }
                _ => {
                    let x = self.declaration(n, false, None)?;
                    h.word(x, e)
                }
            },
            K::SUPER_TYPE_LIST => {
                let x = self.super_types(n);
                if parent.and_then(|p| t.parent_kind(p)) == Some(K::OBJECT_LITERAL) {
                    h.attach(x, e)
                } else {
                    h.word(x, e)
                }
            }
            K::CLASS_BODY => {
                let x = if t.has(n, K::ENUM_ENTRY) {
                    or_verbatim!(self, n, { self.braces(n, true) })
                } else {
                    self.braces(n, true)?
                };
                h.word(x, e)
            }
            K::BLOCK => {
                let x = if pk == Some(K::FUN) {
                    let params = self.non_empty_params(parent.unwrap());
                    let m = self.first_line_measured(d.text("{"), params);
                    let b = self.block(n)?;
                    d.cat(&[m, b])
                } else {
                    self.block(n)?
                };
                h.word(x, e)
            }
            K::PROPERTY_ACCESSOR | K::BACKING_FIELD => {
                let inline = k == K::PROPERTY_ACCESSOR && self.is_inline_getter(n);
                let a = or_verbatim!(self, n, { self.declaration(n, true, None) });
                if inline {
                    let id = self.new_group();
                    let l = d.grouped(Group::new(d.indent(cfg.indent, &[line()])).id(Some(id)));
                    h.line(
                        d.cat(&[
                            l,
                            d.if_group_broken(id, d.indent(cfg.indent, &[a]), a, None),
                        ]),
                        e,
                    )
                } else {
                    h.line(d.indent(cfg.indent, &[hard(), a]), e)
                }
            }
            K::PROPERTY_DELEGATE => {
                let c = self.sigs(n);
                let x = if c.len() != 2 || t.kind(c[0]) != K::BY_KEYWORD || !is_expr(t.kind(c[1])) {
                    self.verbatim(n)
                } else {
                    let i = self.initializer(c[1]);
                    d.cat(&[d.text("by"), i])
                };
                h.word(x, e)
            }
            K::TYPE_REFERENCE => {
                if pk == Some(K::TYPEALIAS) {
                    let function = t.child(n, is_type_element).is_some_and(|f| {
                        t.kind(f) == K::FUNCTION_TYPE
                            && t.param_list(f).is_some_and(|l| t.has_params(l))
                    });
                    let x = self.type_reference(n);
                    return if function {
                        h.word(x, e)
                    } else {
                        h.attach(d.group(&[d.indent(cfg.cont, &[line(), x])]), e)
                    };
                }
                let ret = parent
                    .filter(|&f| {
                        t.kind(f) == K::FUN
                            && t.find(f, K::COLON).and_then(|mut c| {
                                while let Some(s) = t.next(c) {
                                    if t.kind(s) == K::TYPE_REFERENCE {
                                        return Some(s);
                                    }
                                    c = s
                                }
                                None
                            }) == Some(n)
                    })
                    .and_then(|f| self.group_of(t.param_list(f)));
                let x = self.type_reference(n);
                h.word(
                    match ret {
                        Some(g) => d.if_group_broken(g, x, d.flat(x), None),
                        None => x,
                    },
                    e,
                )
            }
            K::TYPE_CONSTRAINT_LIST => {
                let x = or_verbatim!(self, n, { self.type_constraints(n) });
                h.word(x, e)
            }
            K::CONSTRUCTOR_DELEGATION_CALL => {
                let x = or_verbatim!(self, n, {
                    let mut p = self.vec();
                    for c in t.sig(n) {
                        let x = match t.kind(c) {
                            K::CONSTRUCTOR_DELEGATION_REFERENCE => d.text(t.text(c)),
                            K::VALUE_ARGUMENT_LIST => self.arguments(c, None, true),
                            _ => return Err(Unsupported),
                        };
                        p.push(x)
                    }
                    Ok(d.slice(p.into_bump_slice()))
                });
                h.word(x, e)
            }
            K::DESTRUCTURING_DECLARATION_ENTRY => Ok(()),
            _ => {
                let destructuring = pk == Some(K::DESTRUCTURING_DECLARATION);
                match k {
                    K::LPAR if destructuring => {
                        let x = self.destructuring_entries(parent.unwrap())?;
                        return h.word(x, e);
                    }
                    K::COMMA | K::RPAR if destructuring => return Ok(()),
                    K::DOT => {
                        h.same_line()?;
                        h.parts.push(d.text("."));
                        h.space = false;
                        return Ok(());
                    }
                    K::LPAR | K::RPAR => return h.attach(d.text(t.text(n)), e),
                    K::COLON => {
                        return if t.next_code(n).is_some_and(|c| {
                            matches!(
                                t.kind(c),
                                K::SUPER_TYPE_LIST | K::CONSTRUCTOR_DELEGATION_CALL
                            )
                        }) {
                            h.word(d.text(":"), e)
                        } else {
                            h.attach(d.text(":"), e)
                        };
                    }
                    _ => {}
                }
                let expr = is_expr(k);
                if expr
                    && let Some(p) = previous
                    && t.is_cmt(p)
                    && t.follows_equals(n)
                {
                    if t.inline_comment(p) {
                        let x = self.initializer(n);
                        return h.attach(x, e);
                    }
                    let x = self.measured(None, None, |b| b.element(n));
                    return h.line(d.indent(cfg.cont, &[hard(), x]), e);
                }
                if expr && t.is(previous, K::EQ) {
                    let x = match pk {
                        Some(K::VALUE_PARAMETER) => {
                            let x = self.element(n);
                            return h.word(x, e);
                        }
                        Some(K::FUN) => {
                            let params = self.non_empty_params(parent.unwrap());
                            self.measured(None, params, |b| b.function_body(n))?
                        }
                        _ => self.initializer(n),
                    };
                    return h.attach(x, e);
                }
                if k == K::WHERE_KEYWORD {
                    let owner = parent.unwrap();
                    let params = if pk == Some(K::FUN) {
                        let l = self.non_empty_params(owner);
                        self.group_of(l)
                    } else {
                        None
                    };
                    let sep = match params {
                        None => line(),
                        Some(g) => d.if_group_broken(g, line(), line(), Some(space())),
                    };
                    let with = self.broken_super_types.get(&owner).copied();
                    return h.line(
                        d.grouped(Group {
                            aligned: Some(cfg.cont + 6),
                            ..Group::new(d.indent(cfg.cont, &[sep, d.text("where")])).with(with)
                        }),
                        e,
                    );
                }
                if k == K::IDENTIFIER || k == K::EQ || is_keyword(k) {
                    return h.word(d.text(t.text(n)), e);
                }
                Err(Unsupported)
            }
        }
    }
    fn function_body(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let params = self.body_params;
        let sig = match self.group_of(params) {
            None => empty(),
            Some(g) => d.if_group_broken(
                g,
                empty(),
                empty(),
                Some(d.short(SHORT_SIGNATURE, empty(), self.too_wide, true)),
            ),
        };
        let body = match self.kind(n) {
            K::WHEN => {
                let w = self.when_header(n);
                let m = self.first_line_measured(d.cat(&[space(), w, d.text(" {")]), params);
                let i = self.initializer(n);
                d.cat(&[m, i])
            }
            K::TRY => {
                let m = self.first_line_measured(d.text(" try {"), params);
                let i = self.initializer(n);
                d.cat(&[m, i])
            }
            K::IF => {
                let i = self.initializer(n);
                self.if_body_measured(n, i)?
            }
            _ if self.is_logical(n) => {
                let g = self.body_group();
                match self.logical(
                    n,
                    Logical {
                        breaks_with: g,
                        after_equals: true,
                        ..Default::default()
                    },
                ) {
                    Ok(x) => x,
                    Err(_) => self.initializer(n),
                }
            }
            _ if self.unwrapped_body(n).is_some() => self.wrapped_body(n),
            _ => self.initializer(n),
        };
        Ok(d.cat(&[sig, body]))
    }
    fn is_inline_getter(&self, n: N) -> bool {
        let t = self.syntax;
        let Some(prop) = t.parent(n).filter(|&p| t.kind(p) == K::PROPERTY) else {
            return false;
        };
        let mut p = t.prev(n);
        while let Some(x) = p {
            if t.is_cmt(x) {
                return false;
            }
            if !is_ws(t.kind(x)) {
                break;
            }
            p = t.prev(x)
        }
        t.has(n, K::GET_KEYWORD)
            && t.expr(n).is_some()
            && t.has(n, K::EQ)
            && t.modifiers(n).is_none()
            && !t.kids(n).any(|c| t.is_cmt(c))
            && t.of(prop, K::PROPERTY_ACCESSOR).count() == 1
            && t.after_eq(prop).is_none()
            && !t.has(prop, K::PROPERTY_DELEGATE)
            && !t.has(prop, K::BACKING_FIELD)
    }
    pub fn annotated(&mut self, n: N, lambda_id: Option<GroupId>) -> LayoutResult<DocRef<'a>> {
        let t = self.syntax;
        let children = self.list(n);
        let bi = children
            .iter()
            .rposition(|&c| !is_ws(t.kind(c)) && !t.empty(c))
            .ok_or(Unsupported)?;
        let base = children[bi];
        ensure(is_expr(t.kind(base)) && t.kind(base) != K::ANNOTATED_EXPRESSION)?;
        let own = matches!(t.parent_kind(n), Some(K::BLOCK | K::SCRIPT_INITIALIZER))
            || t.starts_initializer(n);
        let m = self.modifier_parts(&children[..bi], own)?;
        let b = match lambda_id {
            None => self.element(base),
            Some(_) => self.trailing_lambda(base, None, None, lambda_id),
        };
        Ok(self.docs.cat(&[m, b]))
    }
    fn modifier_parts(&mut self, children: &[N], own_line: bool) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let mut p: Parts<'a> = self.vec();
        let mut last_ann: Option<N> = None;
        let sep = if own_line { hard() } else { space() };
        for &c in children {
            let k = t.kind(c);
            if is_ws(k) || t.empty(c) {
                continue;
            }
            if is_comment(k) {
                ensure(own_line)?;
                let eol = k == K::EOL_COMMENT;
                let attached = !t.nl_before(c)
                    && (eol || t.nl_after(c))
                    && p.last().is_some_and(|l| l.is_hard_line());
                if attached {
                    p.pop();
                }
                let ann = p
                    .last()
                    .copied()
                    .filter(|_| attached && t.is(last_ann, K::ANNOTATION_ENTRY));
                let x = self.comment(c);
                let doc = match ann {
                    _ if !attached => x,
                    Some(a) if eol && !a.hard => {
                        p.pop();
                        let same = d.cat(&[a, space(), x]);
                        d.fits(same, same, d.cat(&[x, hard(), a]))
                    }
                    _ => d.cat(&[space(), x]),
                };
                p.push(doc);
                p.push(hard());
            } else if is_modifier(k) {
                p.push(d.text(t.text(c)));
                p.push(space())
            } else if k == K::CONTEXT_PARAMETER_LIST {
                let x = self.context_parameters(c, false);
                p.push(x);
                p.push(sep)
            } else {
                last_ann = Some(c);
                let x = self.annotation(c);
                p.push(x);
                p.push(sep)
            }
        }
        Ok(d.slice(p.into_bump_slice()))
    }
    fn context_parameters(&mut self, n: N, last: bool) -> DocRef<'a> {
        self.comma_list(
            n,
            |k| matches!(k, K::VALUE_PARAMETER | K::CONTEXT_RECEIVER),
            |b, i| {
                if b.kind(i) == K::VALUE_PARAMETER {
                    b.parameter(i)
                } else {
                    b.context_receiver(i)
                }
            },
            false,
            None,
            (K::LPAR, K::RPAR),
            last,
            Some(K::CONTEXT_KEYWORD),
        )
    }
    fn context_receiver(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        or_verbatim!(self, n, {
            let mut p = self.vec();
            for c in t.sig(n) {
                let x = match t.kind(c) {
                    K::TYPE_REFERENCE => self.type_reference(c),
                    K::LABEL_QUALIFIER if !t.any_comment(c) => d.owned(&t.compact_text(c)),
                    _ => return Err(Unsupported),
                };
                p.push(x)
            }
            Ok(d.slice(p.into_bump_slice()))
        })
    }
    pub fn initializer(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        let cont = self.cfg.cont;
        let first = t.leftmost(n);
        if t.kind(first) == K::ANNOTATED_EXPRESSION && t.starts_initializer(first) {
            let x = self.measured(None, None, |b| b.element(n));
            return d.indent(cont, &[hard(), x]);
        }
        if t.is_logical(n) {
            return match self.logical(
                n,
                Logical {
                    after_equals: true,
                    ..Default::default()
                },
            ) {
                Ok(x) => x,
                Err(_) => {
                    let v = self.verbatim(n);
                    d.cat(&[space(), v])
                }
            };
        }
        let x = self.element(n);
        let k = t.kind(n);
        let same = d.cat(&[space(), x]);
        if matches!(k, K::CALL_EXPRESSION | K::LAMBDA_EXPRESSION)
            && matches!(
                t.parent_kind(n),
                Some(K::PROPERTY | K::BACKING_FIELD | K::DESTRUCTURING_DECLARATION | K::FUN)
            )
        {
            let head = if k == K::LAMBDA_EXPRESSION {
                self.lambda_head(n)
            } else {
                self.call_head(n)
            };
            return d.fits_with(
                d.cat(&[space(), head]),
                same,
                d.indent(cont, &[hard(), x]),
                None,
                true,
            );
        }
        if matches!(
            k,
            K::CALL_EXPRESSION | K::LAMBDA_EXPRESSION | K::IF | K::TRY
        ) || is_qualified(k)
            || t.is_elvis(n)
            || t.precedence(n).is_some()
            || t.is_paren_infix_chain(n)
            || x.hard
        {
            return same;
        }
        d.group(&[d.indent(cont, &[line(), x])])
    }
    fn wrapped_body(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let cont = self.cfg.cont;
        let x = self.element(n);
        let same = d.cat(&[space(), x]);
        let wrapped = if x.hard {
            same
        } else {
            d.group(&[d.indent(cont, &[line(), x])])
        };
        let Some(id) = self.body_group() else {
            return wrapped;
        };
        let unwrapped = match self.unwrapped_body(n) {
            Some(b) if self.kind(b) == K::CALL_EXPRESSION => {
                let h = self.call_head(b);
                d.fits_with(
                    d.cat(&[space(), h]),
                    same,
                    d.indent(cont, &[hard(), x]),
                    None,
                    true,
                )
            }
            _ => same,
        };
        d.if_group_broken(id, unwrapped, wrapped, Some(unwrapped))
    }
    pub fn parameters(&mut self, n: N) -> DocRef<'a> {
        let t = self.syntax;
        let params = || t.of(n, K::VALUE_PARAMETER);
        let force = params().nth(1).is_some() && params().any(|p| self.declares_something(p));
        let id = self.param_group(n);
        self.comma_list(
            n,
            |k| k == K::VALUE_PARAMETER,
            |b, i| b.parameter(i),
            force,
            Some(id),
            (K::LPAR, K::RPAR),
            false,
            None,
        )
    }
    fn declares_something(&self, p: N) -> bool {
        let t = self.syntax;
        let ty = t
            .find(p, K::TYPE_REFERENCE)
            .and_then(|r| t.child(r, is_type_element))
            .and_then(|e| {
                if t.kind(e) == K::NULLABLE_TYPE {
                    t.child(e, is_type_element)
                } else {
                    Some(e)
                }
            });
        t.after_eq(p).is_some()
            || t.child(p, |k| matches!(k, K::VAL_KEYWORD | K::VAR_KEYWORD))
                .is_some()
            || t.is(ty, K::FUNCTION_TYPE)
            || t.modifiers(p).is_some_and(|m| {
                t.has(m, K::VARARG_KEYWORD)
                    || t.has(m, K::ANNOTATION_ENTRY)
                    || t.of(m, K::ANNOTATION)
                        .any(|a| t.has(a, K::ANNOTATION_ENTRY))
            })
    }
    pub fn parameter(&mut self, n: N) -> DocRef<'a> {
        or_verbatim!(self, n, { self.declaration(n, false, None) })
    }

    fn super_types(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        let owner = t.parent(n).unwrap();
        let group = if is_class(t.kind(owner)) {
            self.constructor_group(owner)
        } else {
            None
        };
        let literal = t.parent_kind(owner) == Some(K::OBJECT_LITERAL);
        let sig: &[N] = self.collect(t.kids(n).filter(|&c| !is_ws(t.kind(c))));
        let entry = |c: N| is_super_entry(t.kind(c));
        let entries: &[N] = self.collect(sig.iter().copied().filter(|&c| entry(c)));
        let code: &[N] = self.collect(sig.iter().copied().filter(|&c| !t.is_cmt(c)));
        let comments: Vec<&[N]> = entries
            .iter()
            .map(|e| {
                let z = sig.iter().position(|c| c == e).unwrap();
                let k = sig[..z].iter().rev().take_while(|&&c| t.is_cmt(c)).count();
                &sig[z - k..z]
            })
            .collect();
        let commented = comments.iter().any(|c| !c.is_empty());
        let supported = code.len() + 1 == entries.len() * 2
            && code
                .iter()
                .enumerate()
                .all(|(i, &c)| (i % 2 == 0) == entry(c))
            && comments[0].is_empty()
            && sig.last() == entries.last()
            && !entries.iter().any(|&e| t.ends_with_line_comment(e));
        if !supported || (literal && commented) {
            let v = self.verbatim(n);
            return if literal { d.cat(&[space(), v]) } else { v };
        }
        let mut p = self.vec();
        if literal {
            p.push(line())
        }
        for (i, &e) in entries.iter().enumerate() {
            if i > 0 {
                let cs = comments[i];
                let inline = cs.iter().all(|&c| t.leads_item(c));
                let k = cs
                    .iter()
                    .take_while(|&&c| !inline && !t.nl_before(c))
                    .count();
                p.push(d.text(","));
                let x = self.spaced_comments(&cs[..k]);
                p.push(x);
                p.push(if commented {
                    hard()
                } else {
                    match group {
                        None => line(),
                        Some(g) => d.if_group_broken(g, hard(), space(), None),
                    }
                });
                let x = self.comments_then(&cs[k..], if inline { space() } else { hard() });
                p.push(x);
            }
            let x = self.super_type_entry(e);
            p.push(d.at_line(x));
        }
        let id = self.new_group();
        if !literal && entries.len() > 1 {
            self.broken_super_types
                .insert(owner, if commented { id } else { group.unwrap_or(id) });
        }
        d.grouped(Group::new(d.indent(self.cfg.cont, &[d.slice(p.into_bump_slice())])).id(Some(id)))
    }
    pub fn type_reference(&mut self, n: N) -> DocRef<'a> {
        or_verbatim!(self, n, { self.type_element(n) })
    }
    fn type_element(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let mut p = self.vec();
        for c in t.sig(n) {
            let k = t.kind(c);
            let x = match k {
                K::MODIFIER_LIST => {
                    let l = self.list(c);
                    self.modifier_parts(l, false)?
                }
                K::TYPE_REFERENCE => self.type_reference(c),
                _ if is_type_element(k) || k == K::FUNCTION_TYPE_RECEIVER => {
                    self.type_element(c)?
                }
                K::TYPE_ARGUMENT_LIST => self.type_list(c),
                K::CONTEXT_PARAMETER_LIST => {
                    let x = self.context_parameters(c, true);
                    d.cat(&[x, space()])
                }
                K::VALUE_PARAMETER_LIST => {
                    let last = t.parent(n).and_then(|p| t.parent_kind(p)) == Some(K::FUNCTION_TYPE)
                        || t.ancestors(n).any(|a| is_super_entry(t.kind(a)));
                    self.comma_list(
                        c,
                        |k| k == K::VALUE_PARAMETER,
                        |b, i| b.parameter(i),
                        false,
                        None,
                        (K::LPAR, K::RPAR),
                        last,
                        None,
                    )
                }
                K::REFERENCE_EXPRESSION => self.atom(c)?,
                K::ARROW => d.text(" -> "),
                K::OR => d.text(" | "),
                K::AND => d.text(" & "),
                K::DOT | K::LPAR | K::RPAR | K::QUEST | K::DYNAMIC_KEYWORD => self.txt(c),
                _ => return Err(Unsupported),
            };
            p.push(x);
        }
        Ok(d.slice(p.into_bump_slice()))
    }
    pub fn type_list(&mut self, n: N) -> DocRef<'a> {
        self.comma_list(
            n,
            |k| matches!(k, K::TYPE_PROJECTION | K::TYPE_PARAMETER),
            |b, i| b.type_part(i),
            false,
            None,
            (K::LT, K::GT),
            true,
            None,
        )
    }
    fn type_constraints(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let c = self.sigs(n);
        let cm = |i: usize| t.is_cmt(c[i]);
        let after = |i: usize| {
            cm(i)
                && c[..i]
                    .iter()
                    .rev()
                    .find(|&&x| !t.is_cmt(x))
                    .is_some_and(|&x| t.kind(x) == K::COMMA)
        };
        let leading = |i: usize| {
            after(i)
                && t.leads_item(c[i])
                && c[i + 1..]
                    .iter()
                    .find(|&&x| !t.leads_item(x))
                    .is_some_and(|&x| t.kind(x) == K::TYPE_CONSTRAINT)
        };
        let before = |i: usize| cm(i) && !after(i);
        ensure(!(0..c.len()).any(|i| before(i) && !t.inline_comment(c[i])))?;
        let sep = if (0..c.len()).any(|i| after(i) && !leading(i)) {
            hard()
        } else {
            let m = self.header_mark(t.parent(n).unwrap());
            d.since(m, hard(), space())
        };
        let mut p = self.vec();
        let mut pending = None;
        for (i, &x) in c.iter().enumerate() {
            if t.kind(x) == K::TYPE_CONSTRAINT || leading(i) {
                p.extend(pending.take());
                if cm(i) {
                    let y = self.comment(x);
                    p.push(y);
                    p.push(space())
                } else {
                    let y = self.type_part(x);
                    p.push(y)
                }
            } else if t.kind(x) == K::COMMA {
                p.push(d.text(","));
                pending = Some(sep)
            } else if before(i) || (cm(i) && !t.nl_before(x)) {
                p.push(space());
                let y = self.comment(x);
                p.push(y)
            } else if cm(i) {
                p.push(pending.unwrap_or(hard()));
                let y = self.comment(x);
                p.push(y);
                pending = Some(hard())
            } else {
                return Err(Unsupported);
            }
        }
        Ok(d.at_col(d.slice(p.into_bump_slice())))
    }
    fn type_part(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        or_verbatim!(self, n, {
            let mut p = self.vec();
            for c in t.sig(n) {
                let x = match t.kind(c) {
                    K::MODIFIER_LIST => {
                        let l = self.list(c);
                        self.modifier_parts(l, false)?
                    }
                    K::TYPE_REFERENCE => self.type_reference(c),
                    K::REFERENCE_EXPRESSION => self.atom(c)?,
                    K::IDENTIFIER | K::MUL => self.txt(c),
                    K::COLON => d.text(" : "),
                    _ => return Err(Unsupported),
                };
                p.push(x);
            }
            Ok(d.slice(p.into_bump_slice()))
        })
    }
    fn destructuring_entries(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let c = self.sigs(n);
        let open = c.iter().position(|&x| t.kind(x) == K::LPAR);
        let close = c.iter().position(|&x| t.kind(x) == K::RPAR);
        let (Some(open), Some(close)) = (open, close) else {
            return Err(Unsupported);
        };
        ensure(
            c[..open]
                .iter()
                .any(|&x| matches!(t.kind(x), K::VAL_KEYWORD | K::VAR_KEYWORD))
                && t.parenthesized_names(n)
                && !c[open..close].iter().any(|&x| t.is_cmt(x)),
        )?;
        let mut p = self.vec();
        p.push(d.text("("));
        for (i, e) in t.of(n, K::DESTRUCTURING_DECLARATION_ENTRY).enumerate() {
            ensure(t.modifiers(e).is_none())?;
            if i > 0 {
                p.push(d.text(", "))
            }
            p.push(self.txt(t.find(e, K::IDENTIFIER).ok_or(Unsupported)?));
            if t.has(e, K::COLON)
                && let Some(ty) = t.find(e, K::TYPE_REFERENCE)
            {
                p.push(d.text(": "));
                let x = self.type_reference(ty);
                p.push(x)
            }
        }
        p.push(d.text(")"));
        Ok(d.slice(p.into_bump_slice()))
    }
    pub fn annotation(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        or_verbatim!(self, n, {
            ensure(matches!(t.kind(n), K::ANNOTATION_ENTRY | K::ANNOTATION))?;
            let mut p = self.vec();
            let mut prev = None;
            for c in t.sig(n) {
                let k = t.kind(c);
                if k == K::ANNOTATION_ENTRY && prev == Some(k) {
                    p.push(space())
                }
                prev = Some(k);
                let x = match k {
                    K::AT | K::COLON | K::LBRACKET | K::RBRACKET => self.txt(c),
                    K::ANNOTATION_ENTRY => self.annotation(c),
                    K::ANNOTATION_TARGET => self.atom(c)?,
                    K::CONSTRUCTOR_CALLEE => self.constructor_callee(c)?,
                    K::VALUE_ARGUMENT_LIST => self.arguments(c, None, false),
                    _ => return Err(Unsupported),
                };
                p.push(x);
            }
            Ok(d.slice(p.into_bump_slice()))
        })
    }
    fn constructor_callee(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let s = self.sigs(n);
        ensure(s.len() == 1 && self.kind(s[0]) == K::TYPE_REFERENCE)?;
        Ok(self.type_reference(s[0]))
    }
    fn super_type_entry(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        or_verbatim!(self, n, {
            let mut p = self.vec();
            for c in t.sig(n) {
                let k = t.kind(c);
                let x = match k {
                    K::TYPE_REFERENCE => self.type_reference(c),
                    K::CONSTRUCTOR_CALLEE => {
                        let callee = self.constructor_callee(c)?;
                        if t.kind(n) == K::SUPER_TYPE_CALL_ENTRY && t.values(n).next().is_some() {
                            let f = d.flat(callee);
                            d.fits(d.cat(&[f, d.text("(")]), f, callee)
                        } else {
                            callee
                        }
                    }
                    K::VALUE_ARGUMENT_LIST => self.arguments(c, None, true),
                    K::BY_KEYWORD => d.text(" by "),
                    _ if is_expr(k) => self.element(c),
                    _ => return Err(Unsupported),
                };
                p.push(x);
            }
            Ok(d.slice(p.into_bump_slice()))
        })
    }
    pub fn object_literal(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let s = self.sigs(n);
        ensure(s.len() == 1 && self.kind(s[0]) == K::OBJECT_DECLARATION)?;
        self.declaration(s[0], false, None)
    }
    pub fn enum_entry(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let d = self.docs;
        let t = self.syntax;
        let children = self.list(n);
        let code = &children[..self.enum_entry_code_size(children)];
        let z = code
            .iter()
            .take_while(|&&c| !matches!(t.kind(c), K::COMMA | K::SEMICOLON))
            .count();
        let (core, term) = code.split_at(z);
        ensure(
            !term.iter().any(|&c| t.is_cmt(c))
                && !core
                    .iter()
                    .rev()
                    .find(|&&c| !is_ws(t.kind(c)))
                    .is_some_and(|&c| t.ends_with_line_comment(c)),
        )?;
        let mut s = t.next(n);
        let mut is_last = true;
        while let Some(x) = s {
            if t.kind(x) == K::ENUM_ENTRY {
                is_last = false;
                break;
            }
            s = t.next(x)
        }
        let body = self.declaration(n, true, Some(core))?;
        let comma = if !is_last || self.cfg.trailing_commas {
            d.text(",")
        } else {
            empty()
        };
        let semi = if !term.iter().any(|&c| t.kind(c) == K::SEMICOLON) {
            empty()
        } else if self.cfg.trailing_commas {
            d.cat(&[hard(), d.text(";")])
        } else {
            d.text(";")
        };
        Ok(d.cat(&[body, comma, semi]))
    }
    pub fn script_body(&mut self, n: N) -> LayoutResult<DocRef<'a>> {
        let b = self.find(n, K::BLOCK).ok_or(Unsupported)?;
        let l = self.list(b);
        let p = self.members(l, |b, n| Ok(b.element(n)), |_, _| false, false)?;
        Ok(self.docs.slice(p.into_bump_slice()))
    }
    pub fn imports(&mut self, n: N) -> DocRef<'a> {
        let d = self.docs;
        let t = self.syntax;
        if t.any_comment(n) {
            return self.verbatim(n);
        }
        let mut p = self.vec();
        for (i, x) in t.of(n, K::IMPORT_DIRECTIVE).enumerate() {
            if i > 0 {
                p.push(hard())
            }
            p.push(d.owned(&t.compact_text(x)))
        }
        d.slice(p.into_bump_slice())
    }
}
