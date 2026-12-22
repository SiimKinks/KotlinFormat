use crate::{doc::*, tree::*};
use bumpalo::Bump;
use std::collections::{HashMap, HashSet};
use std::hash::{BuildHasherDefault, Hasher};
use std::ops::Range;

#[derive(Default)]
pub struct Fx(u64);
impl Hasher for Fx {
    fn finish(&self) -> u64 {
        self.0
    }
    fn write(&mut self, b: &[u8]) {
        for &x in b {
            self.write_u32(x as u32)
        }
    }
    fn write_u32(&mut self, n: u32) {
        self.0 = (self.0.rotate_left(5) ^ n as u64).wrapping_mul(0x517c_c1b7_2722_0a95)
    }
}
pub type Map<V> = HashMap<N, V, BuildHasherDefault<Fx>>;
pub type Set = HashSet<N, BuildHasherDefault<Fx>>;

pub struct Unsupported;
pub type R<T> = Result<T, Unsupported>;
pub type BV<'a, V> = bumpalo::collections::Vec<'a, V>;
pub type Parts<'a> = BV<'a, D<'a>>;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Inference {
    Literals,
    NamedCalls,
    Expressions,
}
#[derive(Clone, Debug, PartialEq)]
pub struct Config {
    pub inference: Inference,
    pub explicit_api: bool,
    pub disabled: Vec<String>,
    pub max: i32,
    pub indent: i32,
    pub cont: i32,
    pub named_lines: bool,
    pub trailing_commas: bool,
    pub range_spaces: bool,
}
impl Default for Config {
    fn default() -> Self {
        Config {
            inference: Inference::NamedCalls,
            explicit_api: true,
            disabled: vec![],
            max: 120,
            indent: 2,
            cont: 4,
            named_lines: true,
            trailing_commas: false,
            range_spaces: true,
        }
    }
}

pub const SHORT_SIGNATURE: i32 = 65;
pub const NESTED_CALL: i32 = 60;
pub const SHORT_IF: i32 = 65;
pub const VERY_SHORT: i32 = 25;

pub struct B<'a> {
    pub t: T<'a>,
    pub d: Dx<'a>,
    pub cfg: &'a Config,
    pub groups: u32,
    pub marks: u32,
    pub parameter_groups: Map<Gid>,
    pub argument_groups: Map<Gid>,
    pub broken_super_types: Map<Gid>,
    pub header_marks: Map<u32>,
    pub short_script_chains: Set,
    pub very_short_chains: Set,
    pub claimed: Set,
    pub if_comments: Map<bool>,
    pub too_wide: D<'a>,
    pub measured_with: Option<Gid>,
    pub body_params: Option<N>,
    pub in_template: bool,
    pub fallbacks: Vec<(Range<usize>, K)>,
    pub anchored: Vec<Range<usize>>,
    pub brace_groups: Vec<Gid>,
    pub kdoc_after_code: bool,
}
impl<'a> std::ops::Deref for B<'a> {
    type Target = T<'a>;
    #[inline]
    fn deref(&self) -> &T<'a> {
        &self.t
    }
}

#[macro_export]
macro_rules! or_verbatim {
    ($s:ident, $n:expr, $body:block) => {{
        let mut build = || -> $crate::builder::R<$crate::doc::D<'a>> { $body };
        match build() {
            Ok(d) => d,
            Err(_) => $s.verbatim($n),
        }
    }};
}

pub fn ensure(ok: bool) -> R<()> {
    if ok { Ok(()) } else { Err(Unsupported) }
}

impl<'a> B<'a> {
    pub fn new(t: T<'a>, bump: &'a Bump, cfg: &'a Config) -> Self {
        let d = Dx(bump);
        B {
            t,
            d,
            cfg,
            groups: 0,
            marks: 0,
            parameter_groups: Map::default(),
            argument_groups: Map::default(),
            broken_super_types: Map::default(),
            header_marks: Map::default(),
            short_script_chains: Set::default(),
            very_short_chains: Set::default(),
            claimed: Set::default(),
            if_comments: Map::default(),
            too_wide: d.owned(&" ".repeat(cfg.max as usize + 1)),
            measured_with: None,
            body_params: None,
            in_template: false,
            fallbacks: vec![],
            anchored: vec![],
            brace_groups: vec![],
            kdoc_after_code: false,
        }
    }
    pub fn gid(&mut self) -> Gid {
        self.groups += 1;
        self.groups - 1
    }
    pub fn mid(&mut self) -> u32 {
        self.marks += 1;
        self.marks - 1
    }
    pub fn vec<V>(&self) -> BV<'a, V> {
        BV::new_in(self.d.0)
    }
    pub fn txt(&self, n: N) -> D<'a> {
        self.d.text(self.t.text(n))
    }
    pub fn sigs(&self, n: N) -> &'a [N] {
        let mut v = BV::with_capacity_in(8, self.d.0);
        v.extend(self.t.sig(n));
        v.into_bump_slice()
    }
    pub fn list(&self, n: N) -> &'a [N] {
        let mut v = self.vec();
        v.extend(self.t.kids(n));
        v.into_bump_slice()
    }
    pub fn collect<V, I: Iterator<Item = V>>(&self, it: I) -> &'a [V] {
        let mut v = self.vec();
        v.extend(it);
        v.into_bump_slice()
    }
    pub fn param_group(&mut self, list: N) -> Gid {
        if let Some(&g) = self.parameter_groups.get(&list) {
            return g;
        }
        let g = self.gid();
        self.parameter_groups.insert(list, g);
        g
    }
    pub fn header_mark(&mut self, n: N) -> u32 {
        if let Some(&m) = self.header_marks.get(&n) {
            return m;
        }
        let m = self.mid();
        self.header_marks.insert(n, m);
        m
    }
    pub fn group_of(&self, list: Option<N>) -> Option<Gid> {
        self.parameter_groups.get(&list?).copied()
    }
    pub fn body_group(&self) -> Option<Gid> {
        self.group_of(self.body_params)
    }
    pub fn non_empty_params(&self, n: N) -> Option<N> {
        self.t.param_list(n).filter(|&l| self.t.has_params(l))
    }
    pub fn constructor_group(&self, class: N) -> Option<Gid> {
        self.group_of(
            self.t
                .find(class, K::PRIMARY_CONSTRUCTOR)
                .and_then(|c| self.non_empty_params(c)),
        )
    }

    pub fn build(&mut self) -> D<'a> {
        let nodes = self.list(0);
        let parts = self
            .members(
                nodes,
                |b, n| Ok(b.element(n)),
                |t, n| {
                    matches!(
                        t.kind(n),
                        K::FILE_ANNOTATION_LIST | K::PACKAGE_DIRECTIVE | K::IMPORT_LIST
                    )
                },
                true,
            )
            .unwrap_or_else(|_| unreachable!());
        if parts.is_empty() {
            empty()
        } else {
            let mut p = parts;
            p.push(hard());
            self.d.slice(p.into_bump_slice())
        }
    }
    pub fn element(&mut self, n: N) -> D<'a> {
        match self.layout(n) {
            Ok(d) => d,
            Err(_) => self.verbatim(n),
        }
    }
    pub fn layout(&mut self, n: N) -> R<D<'a>> {
        Ok(match self.kind(n) {
            K::FILE_ANNOTATION_LIST => {
                let l = self.list(n);
                let p = self.members(l, |b, n| Ok(b.annotation(n)), |_, _| false, false)?;
                self.d.slice(p.into_bump_slice())
            }
            K::PACKAGE_DIRECTIVE => self.normalized(n),
            K::IMPORT_LIST => self.imports(n),
            K::SCRIPT => return self.script_body(n),
            K::SCRIPT_INITIALIZER => {
                let s = self.sigs(n);
                ensure(s.len() == 1)?;
                self.element(s[0])
            }
            K::CLASS
            | K::ENUM_ENTRY
            | K::OBJECT_DECLARATION
            | K::COMPANION_BLOCK
            | K::FUN
            | K::PROPERTY
            | K::CLASS_INITIALIZER
            | K::SECONDARY_CONSTRUCTOR
            | K::TYPEALIAS
            | K::DESTRUCTURING_DECLARATION => return self.declaration(n, true, None),
            K::CALL_EXPRESSION => return self.call(n, None, None),
            K::DOT_QUALIFIED_EXPRESSION | K::SAFE_ACCESS_EXPRESSION => self.chain(n, None)?.0,
            K::BINARY_EXPRESSION => match self.op_token(n) {
                K::ELVIS => return self.elvis(n),
                K::ANDAND | K::OROR => return self.logical(n, Logical::default()),
                k if is_assign_op(k) => return self.assignment(n),
                _ => return self.operation(n),
            },
            K::LAMBDA_EXPRESSION => return self.lambda(n, None, None, None),
            K::LABELED_EXPRESSION => return self.labeled(n, None, None, None),
            K::ANNOTATED_EXPRESSION => return self.annotated(n, None),
            K::RETURN | K::THROW | K::BREAK | K::CONTINUE => return self.jump(n),
            K::PARENTHESIZED => {
                let id = self.gid();
                return self.parenthesized(n, id);
            }
            K::REFERENCE_EXPRESSION
            | K::THIS_EXPRESSION
            | K::NULL
            | K::BOOLEAN_CONSTANT
            | K::FLOAT_CONSTANT
            | K::CHARACTER_CONSTANT
            | K::INTEGER_CONSTANT => return self.atom(n),
            K::SUPER_EXPRESSION => return self.super_expression(n),
            K::STRING_TEMPLATE => return self.string(n),
            K::CALLABLE_REFERENCE_EXPRESSION | K::CLASS_LITERAL_EXPRESSION => {
                return self.double_colon(n);
            }
            K::PREFIX_EXPRESSION => return self.prefix_expression(n),
            K::POSTFIX_EXPRESSION => return self.postfix_expression(n),
            K::ARRAY_ACCESS_EXPRESSION => return self.array_access(n),
            K::COLLECTION_LITERAL_EXPRESSION => self.brackets(n, None),
            K::BINARY_WITH_TYPE | K::IS_EXPRESSION => return self.type_check(n),
            K::OBJECT_LITERAL => return self.object_literal(n),
            K::IF => {
                let e = self.end_of_chain(n);
                return self.if_expression(n, None, &[], e);
            }
            K::WHEN => return self.when_expression(n),
            K::TRY => return self.try_expression(n),
            K::FOR => return self.for_loop(n),
            K::WHILE => return self.while_loop(n),
            K::DO_WHILE => return self.do_while_loop(n),
            K::SEMICOLON => self.d.text(";"),
            _ => return Err(Unsupported),
        })
    }
    pub fn atom(&mut self, n: N) -> R<D<'a>> {
        ensure(!self.ws_inside(n))?;
        Ok(self.txt(n))
    }

    pub fn members(
        &mut self,
        nodes: &[N],
        mut member: impl FnMut(&mut Self, N) -> R<D<'a>>,
        blank_after: impl Fn(T<'a>, N) -> bool,
        multiline_props: bool,
    ) -> R<Parts<'a>> {
        let mut items: BV<'a, (N, usize)> = BV::with_capacity_in(nodes.len(), self.d.0);
        let mut newlines = 0;
        for &n in nodes {
            if is_ws(self.kind(n)) {
                newlines += self.text(n).bytes().filter(|&b| b == b'\n').count()
            } else if !self.empty(n) {
                items.push((n, newlines));
                newlines = 0
            }
        }
        let mut docs: Parts<'a> = BV::with_capacity_in(items.len(), self.d.0);
        for &(n, _) in &items {
            let doc = if self.is_cmt(n) {
                self.comment(n)
            } else {
                member(self, n)?
            };
            docs.push(doc)
        }
        let mut parts: Parts<'a> = BV::with_capacity_in(items.len() * 2 + 1, self.d.0);
        let mut line_start: Option<usize> = None;
        let mut ends_with_comment = false;
        for (i, &(n, nl)) in items.iter().enumerate() {
            if self.claimed.contains(&n) {
                continue;
            }
            let same_line = line_start.is_some() && !ends_with_comment && nl == 0;
            let comment = self.is_cmt(n);
            if same_line && (comment || self.kind(n) == K::SEMICOLON) {
                if comment {
                    parts.push(space())
                }
                parts.push(docs[i]);
            } else {
                if let Some(s) = line_start {
                    let blank_line = blank_after(self.t, items[s].0)
                        || nl >= 2
                        || (i..items.len())
                            .find(|&j| !self.is_cmt(items[j].0))
                            .is_some_and(|j| {
                                self.needs_blank(
                                    items[s].0,
                                    docs[s],
                                    items[j].0,
                                    docs[j],
                                    multiline_props,
                                )
                            });
                    parts.push(if blank_line { blank() } else { hard() });
                }
                parts.push(docs[i]);
                line_start = Some(i);
            }
            ends_with_comment = self.kind(n) != K::ENUM_ENTRY && self.ends_with_line_comment(n);
        }
        Ok(parts)
    }
    fn needs_blank(&self, p: N, pd: D<'a>, n: N, nd: D<'a>, multiline_props: bool) -> bool {
        let (pk, nk) = (self.kind(p), self.kind(n));
        if !is_decl(pk) || !is_decl(nk) || (pk == K::ENUM_ENTRY && nk == K::ENUM_ENTRY) {
            return false;
        }
        let groupable = |k| matches!(k, K::PROPERTY | K::DESTRUCTURING_DECLARATION | K::TYPEALIAS);
        !(groupable(pk) && groupable(nk)) || (multiline_props && (pd.hard || nd.hard))
    }
    pub fn measured<V>(
        &mut self,
        id: Option<Gid>,
        params: Option<N>,
        build: impl FnOnce(&mut Self) -> V,
    ) -> V {
        let outer = (self.measured_with, self.body_params);
        (self.measured_with, self.body_params) = (id, params);
        let r = build(self);
        (self.measured_with, self.body_params) = outer;
        r
    }
    pub fn forces_break(&self, list: N) -> bool {
        let t = self.t;
        let args = || t.kids(list).filter(move |&c| is_argument(t.kind(c)));
        if self.cfg.named_lines {
            let named = args().filter(|&a| t.is_named(a)).count();
            if named > 1
                || (named == 1
                    && (args().any(|a| t.is_named(a) && self.has_named_argument(t.expr(a)))
                        || self.only_named_value(list)))
            {
                return true;
            }
        }
        args().nth(1).is_some()
            && args().any(|a| {
                t.expr(a)
                    .is_some_and(|v| t.is_action_lambda(v) || self.very_short_chains.contains(&v))
            })
    }
    fn has_named_argument(&self, n: Option<N>) -> bool {
        let Some(n) = n else { return false };
        match self.kind(n) {
            K::CALL_EXPRESSION => self.values(n).any(|a| self.is_named(a)),
            k if is_qualified(k) => self.has_named_argument(self.selector(n)),
            _ => false,
        }
    }
    fn only_named_value(&self, list: N) -> bool {
        let Some(call) = self
            .parent(list)
            .filter(|&c| self.kind(c) == K::CALL_EXPRESSION)
        else {
            return false;
        };
        let value = match self.parent(call) {
            Some(q) if is_qualified(self.kind(q)) && self.selector(q) == Some(call) => q,
            _ => call,
        };
        let Some(arg) = self.parent(value).filter(|&a| is_argument(self.kind(a))) else {
            return false;
        };
        self.is_named(arg)
            && self.parent(arg).is_some_and(|l| {
                self.kind(l) == K::VALUE_ARGUMENT_LIST
                    && self.kids(l).filter(|&c| is_argument(self.kind(c))).count() == 1
            })
    }
    pub fn block(&mut self, n: N) -> R<D<'a>> {
        self.braces(n, false)
    }
    pub fn braces(&mut self, n: N, declarations: bool) -> R<D<'a>> {
        let children = self.list(n);
        ensure(
            children.first().is_some_and(|&c| self.kind(c) == K::LBRACE)
                && children.last().is_some_and(|&c| self.kind(c) == K::RBRACE),
        )?;
        let inner = &children[1..children.len() - 1];
        let opening = self.opening_comment(inner);
        let mut nodes: BV<'a, N> = self.vec();
        for &c in &inner[opening.len()..] {
            nodes.push(c);
            if self.kind(c) == K::ENUM_ENTRY {
                let l = self.list(c);
                nodes.extend_from_slice(&l[self.enum_entry_code_size(l)..])
            }
        }
        let members = self.members(
            &nodes,
            |b, c| {
                if b.kind(c) == K::ENUM_ENTRY {
                    b.enum_entry(c)
                } else {
                    Ok(b.element(c))
                }
            },
            |t, n| t.ends_empty_enum_entries(n),
            declarations,
        )?;
        let d = self.d;
        let brace = self.opened(d.text("{"), opening);
        Ok(if members.is_empty() {
            if opening.is_empty() {
                d.text("{}")
            } else {
                d.cat(&[brace, hard(), d.text("}")])
            }
        } else {
            let m = d.slice(members.into_bump_slice());
            d.cat(&[
                brace,
                d.indent(self.cfg.indent, &[hard(), m]),
                hard(),
                d.text("}"),
            ])
        })
    }
    pub fn opened(&mut self, open: D<'a>, opening: &[N]) -> D<'a> {
        if opening.is_empty() {
            return open;
        }
        let mut p = self.vec();
        p.push(open);
        for &c in opening {
            if self.is_cmt(c) {
                p.push(space());
                let x = self.comment(c);
                p.push(x)
            }
        }
        self.d.slice(p.into_bump_slice())
    }
    pub fn opening_comment<'b>(&self, inner: &'b [N]) -> &'b [N] {
        let Some(first) = inner.iter().position(|&c| !is_ws(self.kind(c))) else {
            return &[];
        };
        if self.kind(inner[first]) != K::EOL_COMMENT
            || inner[..first].iter().any(|&c| has_nl(self.text(c)))
        {
            &[]
        } else {
            &inner[..first + 1]
        }
    }
    pub fn enum_entry_code_size(&self, l: &[N]) -> usize {
        l.iter()
            .rposition(|&c| {
                let k = self.kind(c);
                !is_ws(k) && !is_comment(k) && !self.empty(c)
            })
            .map_or(0, |i| i + 1)
    }
    pub fn comments_then(&mut self, comments: &[N], after: D<'a>) -> D<'a> {
        let mut p = self.vec();
        for &c in comments {
            let x = self.comment(c);
            p.push(x);
            p.push(after)
        }
        self.d.slice(p.into_bump_slice())
    }
    pub fn spaced_comments(&mut self, comments: &[N]) -> D<'a> {
        let mut p = self.vec();
        for &c in comments {
            p.push(space());
            let x = self.comment(c);
            p.push(x)
        }
        self.d.slice(p.into_bump_slice())
    }
}

#[derive(Default, Clone, Copy)]
pub struct Logical {
    pub break_with: Option<Gid>,
    pub nested: bool,
    pub breaks_with: Option<Gid>,
    pub own: bool,
    pub after_equals: bool,
    pub parenthesized: bool,
}
