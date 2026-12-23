use crate::text::{has_nl, width};
use bumpalo::Bump;
pub type DocRef<'a> = &'a Doc<'a>;
pub type GroupId = u32;

pub struct Doc<'a> {
    pub kind: DocKind<'a>,
    pub hard: bool,
    pub is_flat: bool,
    pub plain: bool,
    pub width: i32,
}

#[derive(Clone, Copy)]
pub enum DocKind<'a> {
    Text(&'a str),
    Verb(&'a str),
    Line(&'static str),
    IfBreak(DocRef<'a>),
    Hard,
    Indent(i32, DocRef<'a>),
    AtLine(DocRef<'a>),
    AtCol(DocRef<'a>),
    Mark(u32),
    Since {
        id: u32,
        broken: DocRef<'a>,
        flat: DocRef<'a>,
    },
    Cat(&'a [DocRef<'a>]),
    Short {
        max: i32,
        short: DocRef<'a>,
        long: DocRef<'a>,
        exact: bool,
    },
    ShortFirst {
        max: i32,
        doc: DocRef<'a>,
    },
    Fits {
        measure: DocRef<'a>,
        flat: DocRef<'a>,
        broken: DocRef<'a>,
        with: Option<GroupId>,
        last: bool,
    },
    IfGroupBroken {
        id: GroupId,
        broken: DocRef<'a>,
        flat: DocRef<'a>,
        undecided: Option<DocRef<'a>>,
    },
    Group(Group<'a>),
    FirstLineEnd,
    AlignedEnd,
}
#[derive(Clone, Copy)]
pub struct Group<'a> {
    pub doc: DocRef<'a>,
    pub force: bool,
    pub id: Option<GroupId>,
    pub with: Option<GroupId>,
    pub last: bool,
    pub aligned: Option<i32>,
}
impl<'a> Group<'a> {
    pub fn new(doc: DocRef<'a>) -> Self {
        Group {
            doc,
            force: false,
            id: None,
            with: None,
            last: false,
            aligned: None,
        }
    }
    pub fn force(self, force: bool) -> Self {
        Group { force, ..self }
    }
    pub fn id(self, id: Option<GroupId>) -> Self {
        Group { id, ..self }
    }
    pub fn with(self, with: Option<GroupId>) -> Self {
        Group { with, ..self }
    }
    pub fn last(self, last: bool) -> Self {
        Group { last, ..self }
    }
}

pub const HAS_LINE_BREAK: i32 = -1;
const fn leaf(kind: DocKind<'static>, hard: bool, is_flat: bool, width: i32) -> Doc<'static> {
    Doc {
        kind,
        hard,
        is_flat,
        plain: !hard && !matches!(kind, DocKind::FirstLineEnd | DocKind::AlignedEnd),
        width,
    }
}
pub static HARD_: Doc<'static> = leaf(DocKind::Hard, true, true, HAS_LINE_BREAK);
pub static LINE_: Doc<'static> = leaf(DocKind::Line(" "), false, false, 1);
pub static SOFT_: Doc<'static> = leaf(DocKind::Line(""), false, false, 0);
pub static EMPTY_: Doc<'static> = leaf(DocKind::Cat(&[]), false, true, 0);
pub static SPACE_: Doc<'static> = leaf(DocKind::Text(" "), false, true, 1);
pub static BLANK_: Doc<'static> = leaf(DocKind::Cat(&[&HARD_, &HARD_]), true, true, HAS_LINE_BREAK);
pub static FIRST_LINE_END: Doc<'static> = leaf(DocKind::FirstLineEnd, false, true, 0);
pub static ALIGNED_END: Doc<'static> = leaf(DocKind::AlignedEnd, false, true, 0);
pub fn hard<'a>() -> DocRef<'a> {
    &HARD_
}
pub fn line<'a>() -> DocRef<'a> {
    &LINE_
}
pub fn soft<'a>() -> DocRef<'a> {
    &SOFT_
}
pub fn empty<'a>() -> DocRef<'a> {
    &EMPTY_
}
pub fn space<'a>() -> DocRef<'a> {
    &SPACE_
}
pub fn blank<'a>() -> DocRef<'a> {
    &BLANK_
}

pub const UNBOUNDED: i32 = i32::MAX;

impl<'a> Doc<'a> {
    pub fn width_or_max(&self) -> i32 {
        if self.width == HAS_LINE_BREAK {
            UNBOUNDED
        } else {
            self.width
        }
    }
    pub fn is_hard_line(&self) -> bool {
        matches!(self.kind, DocKind::Hard)
    }
    fn last_parts<'b>(&'b self, out: &mut Vec<&'b Doc<'a>>) {
        if out.len() >= 2 {
            return;
        }
        match self.kind {
            DocKind::Cat(p) => {
                for d in p.iter().rev() {
                    d.last_parts(out);
                    if out.len() >= 2 {
                        return;
                    }
                }
            }
            DocKind::Indent(_, d) | DocKind::AtLine(d) | DocKind::AtCol(d) => d.last_parts(out),
            DocKind::Group(g) => g.doc.last_parts(out),
            _ => out.push(self),
        }
    }
    pub fn ends_with_brace_line(&self) -> bool {
        let mut v = vec![];
        self.last_parts(&mut v);
        v.len() == 2 && matches!(v[0].kind, DocKind::Text("}")) && v[1].is_hard_line()
    }
}

#[derive(Clone, Copy)]
pub struct DocArena<'a>(pub &'a Bump);
impl<'a> DocArena<'a> {
    #[inline]
    fn mk(self, kind: DocKind<'a>, hard: bool, is_flat: bool, width: i32) -> DocRef<'a> {
        let plain = !hard
            && width != HAS_LINE_BREAK
            && match kind {
                DocKind::Text(_)
                | DocKind::Verb(_)
                | DocKind::Line(_)
                | DocKind::IfBreak(_)
                | DocKind::Mark(_) => true,
                DocKind::Indent(_, d) | DocKind::AtLine(d) | DocKind::AtCol(d) => d.plain,
                DocKind::Cat(_) => unreachable!(),
                DocKind::Group(g) => g.with.is_none() && g.doc.plain,
                _ => false,
            };
        self.0.alloc(Doc {
            kind,
            hard,
            is_flat,
            plain,
            width,
        })
    }
    pub fn text(self, s: &'a str) -> DocRef<'a> {
        debug_assert!(!s.contains('\n'));
        self.mk(DocKind::Text(s), false, true, width(s))
    }
    pub fn owned(self, s: &str) -> DocRef<'a> {
        self.text(self.0.alloc_str(s))
    }
    pub fn join(self, parts: &[&str]) -> DocRef<'a> {
        let mut s = bumpalo::collections::String::with_capacity_in(
            parts.iter().map(|p| p.len()).sum(),
            self.0,
        );
        for p in parts {
            s.push_str(p)
        }
        self.text(s.into_bump_str())
    }
    pub fn verb(self, s: &'a str) -> DocRef<'a> {
        let nl = has_nl(s);
        self.mk(
            DocKind::Verb(s),
            nl,
            true,
            if nl { HAS_LINE_BREAK } else { width(s) },
        )
    }
    pub fn slice(self, p: &'a [DocRef<'a>]) -> DocRef<'a> {
        if p.is_empty() {
            return empty();
        }
        let (mut hard, mut flat, mut plain, mut w) = (false, true, true, 0);
        for d in p {
            hard |= d.hard;
            flat &= d.is_flat;
            plain &= d.plain;
            w = if w == HAS_LINE_BREAK || d.width == HAS_LINE_BREAK {
                HAS_LINE_BREAK
            } else {
                w + d.width
            }
        }
        self.0.alloc(Doc {
            kind: DocKind::Cat(p),
            hard,
            is_flat: flat,
            plain,
            width: w,
        })
    }
    pub fn cat(self, p: &[DocRef<'a>]) -> DocRef<'a> {
        if p.is_empty() {
            empty()
        } else {
            self.slice(self.0.alloc_slice_copy(p))
        }
    }
    pub fn indent(self, n: i32, p: &[DocRef<'a>]) -> DocRef<'a> {
        let d = if p.len() == 1 { p[0] } else { self.cat(p) };
        self.mk(DocKind::Indent(n, d), d.hard, d.is_flat, d.width)
    }
    pub fn if_break(self, d: DocRef<'a>) -> DocRef<'a> {
        self.mk(DocKind::IfBreak(d), false, false, 0)
    }
    pub fn at_line(self, d: DocRef<'a>) -> DocRef<'a> {
        self.mk(DocKind::AtLine(d), d.hard, d.is_flat, d.width)
    }
    pub fn at_col(self, d: DocRef<'a>) -> DocRef<'a> {
        self.mk(DocKind::AtCol(d), d.hard, d.is_flat, d.width)
    }
    pub fn mark(self, id: u32) -> DocRef<'a> {
        self.mk(DocKind::Mark(id), false, true, 0)
    }
    pub fn since(self, id: u32, broken: DocRef<'a>, flat: DocRef<'a>) -> DocRef<'a> {
        self.mk(
            DocKind::Since { id, broken, flat },
            flat.hard,
            broken.is_flat && flat.is_flat,
            flat.width,
        )
    }
    pub fn short(self, max: i32, short: DocRef<'a>, long: DocRef<'a>, exact: bool) -> DocRef<'a> {
        self.mk(
            DocKind::Short {
                max,
                short,
                long,
                exact,
            },
            short.hard || long.hard,
            short.is_flat && long.is_flat,
            short.width,
        )
    }
    pub fn short_first(self, max: i32, doc: DocRef<'a>) -> DocRef<'a> {
        self.mk(
            DocKind::ShortFirst { max, doc },
            doc.hard,
            doc.is_flat,
            doc.width,
        )
    }
    pub fn fits_with(
        self,
        measure: DocRef<'a>,
        flat: DocRef<'a>,
        broken: DocRef<'a>,
        with: Option<GroupId>,
        last: bool,
    ) -> DocRef<'a> {
        self.mk(
            DocKind::Fits {
                measure,
                flat,
                broken,
                with,
                last,
            },
            flat.hard,
            false,
            flat.width,
        )
    }
    pub fn fits(self, measure: DocRef<'a>, flat: DocRef<'a>, broken: DocRef<'a>) -> DocRef<'a> {
        self.fits_with(measure, flat, broken, None, false)
    }
    pub fn if_group_broken(
        self,
        id: GroupId,
        broken: DocRef<'a>,
        flat: DocRef<'a>,
        undecided: Option<DocRef<'a>>,
    ) -> DocRef<'a> {
        self.mk(
            DocKind::IfGroupBroken {
                id,
                broken,
                flat,
                undecided,
            },
            flat.hard,
            broken.is_flat && flat.is_flat && undecided.is_none_or(|u| u.is_flat),
            flat.width,
        )
    }
    pub fn grouped(self, g: Group<'a>) -> DocRef<'a> {
        self.mk(DocKind::Group(g), g.force || g.doc.hard, false, g.doc.width)
    }
    pub fn group(self, p: &[DocRef<'a>]) -> DocRef<'a> {
        let d = self.cat(p);
        self.grouped(Group::new(d))
    }

    pub fn flat(self, d: DocRef<'a>) -> DocRef<'a> {
        if d.is_flat {
            return d;
        }
        match d.kind {
            DocKind::Line(s) => self.text(s),
            DocKind::IfBreak(_) => empty(),
            DocKind::Indent(n, x) => self.indent(n, &[self.flat(x)]),
            DocKind::AtLine(x) => self.at_line(self.flat(x)),
            DocKind::AtCol(x) => self.at_col(self.flat(x)),
            DocKind::Cat(p) => {
                self.slice(self.0.alloc_slice_fill_iter(p.iter().map(|x| self.flat(x))))
            }
            DocKind::Short {
                max,
                short,
                long,
                exact,
            } => self.short(max, self.flat(short), self.flat(long), exact),
            DocKind::ShortFirst { max, doc } => self.short_first(max, self.flat(doc)),
            DocKind::Fits { flat, .. } => self.flat(flat),
            DocKind::IfGroupBroken {
                id,
                broken,
                flat,
                undecided,
            } => self.if_group_broken(
                id,
                self.flat(broken),
                self.flat(flat),
                undecided.map(|u| self.flat(u)),
            ),
            DocKind::Since { id, broken, flat } => {
                self.since(id, self.flat(broken), self.flat(flat))
            }
            DocKind::Group(g) => self.flat(g.doc),
            _ => d,
        }
    }
    pub fn break_group(self, d: DocRef<'a>, id: GroupId) -> DocRef<'a> {
        let go = |x: DocRef<'a>| self.break_group(x, id);
        let same = |a: DocRef<'a>, b: DocRef<'a>| std::ptr::eq(a, b);
        match d.kind {
            DocKind::Group(g) => {
                if g.id == Some(id) {
                    self.grouped(g.force(true))
                } else {
                    let x = go(g.doc);
                    if same(x, g.doc) {
                        d
                    } else {
                        self.grouped(Group { doc: x, ..g })
                    }
                }
            }
            DocKind::Cat(p) => {
                let v = self.0.alloc_slice_fill_iter(p.iter().map(|x| go(x)));
                if v.iter().zip(p).all(|(a, b)| same(a, b)) {
                    d
                } else {
                    self.slice(v)
                }
            }
            DocKind::IfBreak(x) => {
                let y = go(x);
                if same(x, y) { d } else { self.if_break(y) }
            }
            DocKind::Indent(n, x) => {
                let y = go(x);
                if same(x, y) { d } else { self.indent(n, &[y]) }
            }
            DocKind::AtLine(x) => {
                let y = go(x);
                if same(x, y) { d } else { self.at_line(y) }
            }
            DocKind::AtCol(x) => {
                let y = go(x);
                if same(x, y) { d } else { self.at_col(y) }
            }
            DocKind::Since {
                id: m,
                broken,
                flat,
            } => self.since(m, go(broken), go(flat)),
            DocKind::Short {
                max,
                short,
                long,
                exact,
            } => self.short(max, go(short), go(long), exact),
            DocKind::ShortFirst { max, doc } => self.short_first(max, go(doc)),
            DocKind::Fits {
                measure,
                flat,
                broken,
                with,
                last,
            } => self.fits_with(measure, go(flat), go(broken), with, last),
            DocKind::IfGroupBroken {
                id: i,
                broken,
                flat,
                undecided,
            } => self.if_group_broken(i, go(broken), go(flat), undecided.map(go)),
            _ => d,
        }
    }
}
