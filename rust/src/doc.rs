use bumpalo::Bump;
pub type D<'a> = &'a Doc<'a>;
pub type Gid = u32;

pub struct Doc<'a> {
    pub k: Dk<'a>,
    pub hard: bool,
    pub is_flat: bool,
    pub plain: bool,
    pub width: i32,
}

#[derive(Clone, Copy)]
pub enum Dk<'a> {
    Text(&'a str),
    Verb(&'a str),
    Line(&'static str),
    IfBreak(D<'a>),
    Hard,
    Indent(i32, D<'a>),
    AtLine(D<'a>),
    AtCol(D<'a>),
    Mark(u32),
    Since {
        id: u32,
        brk: D<'a>,
        flat: D<'a>,
    },
    Cat(&'a [D<'a>]),
    Short {
        max: i32,
        short: D<'a>,
        long: D<'a>,
        exact: bool,
    },
    ShortFirst {
        max: i32,
        doc: D<'a>,
    },
    Fits {
        measure: D<'a>,
        flat: D<'a>,
        brk: D<'a>,
        with: Option<Gid>,
        last: bool,
    },
    Igb {
        id: Gid,
        brk: D<'a>,
        flat: D<'a>,
        und: Option<D<'a>>,
    },
    Group(G<'a>),
    FirstLineEnd,
    AlignedEnd,
}
#[derive(Clone, Copy)]
pub struct G<'a> {
    pub doc: D<'a>,
    pub force: bool,
    pub id: Option<Gid>,
    pub with: Option<Gid>,
    pub last: bool,
    pub aligned: Option<i32>,
}
impl<'a> G<'a> {
    pub fn new(doc: D<'a>) -> Self {
        G {
            doc,
            force: false,
            id: None,
            with: None,
            last: false,
            aligned: None,
        }
    }
    pub fn force(self, force: bool) -> Self {
        G { force, ..self }
    }
    pub fn id(self, id: Option<Gid>) -> Self {
        G { id, ..self }
    }
    pub fn with(self, with: Option<Gid>) -> Self {
        G { with, ..self }
    }
    pub fn last(self, last: bool) -> Self {
        G { last, ..self }
    }
}

pub const NO: i32 = -1;
const fn leaf(k: Dk<'static>, hard: bool, is_flat: bool, width: i32) -> Doc<'static> {
    Doc {
        k,
        hard,
        is_flat,
        plain: !hard && !matches!(k, Dk::FirstLineEnd | Dk::AlignedEnd),
        width,
    }
}
pub static HARD_: Doc<'static> = leaf(Dk::Hard, true, true, NO);
pub static LINE_: Doc<'static> = leaf(Dk::Line(" "), false, false, 1);
pub static SOFT_: Doc<'static> = leaf(Dk::Line(""), false, false, 0);
pub static EMPTY_: Doc<'static> = leaf(Dk::Cat(&[]), false, true, 0);
pub static SPACE_: Doc<'static> = leaf(Dk::Text(" "), false, true, 1);
pub static BLANK_: Doc<'static> = leaf(Dk::Cat(&[&HARD_, &HARD_]), true, true, NO);
pub static FIRST_LINE_END: Doc<'static> = leaf(Dk::FirstLineEnd, false, true, 0);
pub static ALIGNED_END: Doc<'static> = leaf(Dk::AlignedEnd, false, true, 0);
pub fn hard<'a>() -> D<'a> {
    &HARD_
}
pub fn line<'a>() -> D<'a> {
    &LINE_
}
pub fn soft<'a>() -> D<'a> {
    &SOFT_
}
pub fn empty<'a>() -> D<'a> {
    &EMPTY_
}
pub fn space<'a>() -> D<'a> {
    &SPACE_
}
pub fn blank<'a>() -> D<'a> {
    &BLANK_
}

pub fn width(s: &str) -> i32 {
    if s.is_ascii() {
        s.len() as i32
    } else {
        s.chars().map(|c| c.len_utf16() as i32).sum()
    }
}
pub const MAX: i32 = i32::MAX;

impl<'a> Doc<'a> {
    pub fn w(&self) -> i32 {
        if self.width == NO { MAX } else { self.width }
    }
    pub fn is_hard_line(&self) -> bool {
        matches!(self.k, Dk::Hard)
    }
    fn last_parts<'b>(&'b self, out: &mut Vec<&'b Doc<'a>>) {
        if out.len() >= 2 {
            return;
        }
        match self.k {
            Dk::Cat(p) => {
                for d in p.iter().rev() {
                    d.last_parts(out);
                    if out.len() >= 2 {
                        return;
                    }
                }
            }
            Dk::Indent(_, d) | Dk::AtLine(d) | Dk::AtCol(d) => d.last_parts(out),
            Dk::Group(g) => g.doc.last_parts(out),
            _ => out.push(self),
        }
    }
    pub fn ends_with_brace_line(&self) -> bool {
        let mut v = vec![];
        self.last_parts(&mut v);
        v.len() == 2 && matches!(v[0].k, Dk::Text("}")) && v[1].is_hard_line()
    }
}

#[derive(Clone, Copy)]
pub struct Dx<'a>(pub &'a Bump);
impl<'a> Dx<'a> {
    #[inline]
    fn mk(self, k: Dk<'a>, hard: bool, is_flat: bool, width: i32) -> D<'a> {
        let plain = !hard
            && width != NO
            && match k {
                Dk::Text(_) | Dk::Verb(_) | Dk::Line(_) | Dk::IfBreak(_) | Dk::Mark(_) => true,
                Dk::Indent(_, d) | Dk::AtLine(d) | Dk::AtCol(d) => d.plain,
                Dk::Cat(_) => unreachable!(),
                Dk::Group(g) => g.with.is_none() && g.doc.plain,
                _ => false,
            };
        self.0.alloc(Doc {
            k,
            hard,
            is_flat,
            plain,
            width,
        })
    }
    pub fn text(self, s: &'a str) -> D<'a> {
        debug_assert!(!s.contains('\n'));
        self.mk(Dk::Text(s), false, true, width(s))
    }
    pub fn owned(self, s: &str) -> D<'a> {
        self.text(self.0.alloc_str(s))
    }
    pub fn join(self, parts: &[&str]) -> D<'a> {
        let mut s = bumpalo::collections::String::with_capacity_in(
            parts.iter().map(|p| p.len()).sum(),
            self.0,
        );
        for p in parts {
            s.push_str(p)
        }
        self.text(s.into_bump_str())
    }
    pub fn verb(self, s: &'a str) -> D<'a> {
        let nl = crate::tree::has_nl(s);
        self.mk(Dk::Verb(s), nl, true, if nl { NO } else { width(s) })
    }
    pub fn slice(self, p: &'a [D<'a>]) -> D<'a> {
        if p.is_empty() {
            return empty();
        }
        let (mut hard, mut flat, mut plain, mut w) = (false, true, true, 0);
        for d in p {
            hard |= d.hard;
            flat &= d.is_flat;
            plain &= d.plain;
            w = if w == NO || d.width == NO {
                NO
            } else {
                w + d.width
            }
        }
        self.0.alloc(Doc {
            k: Dk::Cat(p),
            hard,
            is_flat: flat,
            plain,
            width: w,
        })
    }
    pub fn cat(self, p: &[D<'a>]) -> D<'a> {
        if p.is_empty() {
            empty()
        } else {
            self.slice(self.0.alloc_slice_copy(p))
        }
    }
    pub fn indent(self, n: i32, p: &[D<'a>]) -> D<'a> {
        let d = if p.len() == 1 { p[0] } else { self.cat(p) };
        self.mk(Dk::Indent(n, d), d.hard, d.is_flat, d.width)
    }
    pub fn if_break(self, d: D<'a>) -> D<'a> {
        self.mk(Dk::IfBreak(d), false, false, 0)
    }
    pub fn at_line(self, d: D<'a>) -> D<'a> {
        self.mk(Dk::AtLine(d), d.hard, d.is_flat, d.width)
    }
    pub fn at_col(self, d: D<'a>) -> D<'a> {
        self.mk(Dk::AtCol(d), d.hard, d.is_flat, d.width)
    }
    pub fn mark(self, id: u32) -> D<'a> {
        self.mk(Dk::Mark(id), false, true, 0)
    }
    pub fn since(self, id: u32, brk: D<'a>, flat: D<'a>) -> D<'a> {
        self.mk(
            Dk::Since { id, brk, flat },
            flat.hard,
            brk.is_flat && flat.is_flat,
            flat.width,
        )
    }
    pub fn short(self, max: i32, short: D<'a>, long: D<'a>, exact: bool) -> D<'a> {
        self.mk(
            Dk::Short {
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
    pub fn short_first(self, max: i32, doc: D<'a>) -> D<'a> {
        self.mk(
            Dk::ShortFirst { max, doc },
            doc.hard,
            doc.is_flat,
            doc.width,
        )
    }
    pub fn fits_with(
        self,
        measure: D<'a>,
        flat: D<'a>,
        brk: D<'a>,
        with: Option<Gid>,
        last: bool,
    ) -> D<'a> {
        self.mk(
            Dk::Fits {
                measure,
                flat,
                brk,
                with,
                last,
            },
            flat.hard,
            false,
            flat.width,
        )
    }
    pub fn fits(self, measure: D<'a>, flat: D<'a>, brk: D<'a>) -> D<'a> {
        self.fits_with(measure, flat, brk, None, false)
    }
    pub fn igb(self, id: Gid, brk: D<'a>, flat: D<'a>, und: Option<D<'a>>) -> D<'a> {
        self.mk(
            Dk::Igb { id, brk, flat, und },
            flat.hard,
            brk.is_flat && flat.is_flat && und.is_none_or(|u| u.is_flat),
            flat.width,
        )
    }
    pub fn g(self, g: G<'a>) -> D<'a> {
        self.mk(Dk::Group(g), g.force || g.doc.hard, false, g.doc.width)
    }
    pub fn group(self, p: &[D<'a>]) -> D<'a> {
        let d = self.cat(p);
        self.g(G::new(d))
    }

    pub fn flat(self, d: D<'a>) -> D<'a> {
        if d.is_flat {
            return d;
        }
        match d.k {
            Dk::Line(s) => self.text(s),
            Dk::IfBreak(_) => empty(),
            Dk::Indent(n, x) => self.indent(n, &[self.flat(x)]),
            Dk::AtLine(x) => self.at_line(self.flat(x)),
            Dk::AtCol(x) => self.at_col(self.flat(x)),
            Dk::Cat(p) => self.slice(self.0.alloc_slice_fill_iter(p.iter().map(|x| self.flat(x)))),
            Dk::Short {
                max,
                short,
                long,
                exact,
            } => self.short(max, self.flat(short), self.flat(long), exact),
            Dk::ShortFirst { max, doc } => self.short_first(max, self.flat(doc)),
            Dk::Fits { flat, .. } => self.flat(flat),
            Dk::Igb { id, brk, flat, und } => self.igb(
                id,
                self.flat(brk),
                self.flat(flat),
                und.map(|u| self.flat(u)),
            ),
            Dk::Since { id, brk, flat } => self.since(id, self.flat(brk), self.flat(flat)),
            Dk::Group(g) => self.flat(g.doc),
            _ => d,
        }
    }
    pub fn break_group(self, d: D<'a>, id: Gid) -> D<'a> {
        let go = |x: D<'a>| self.break_group(x, id);
        let same = |a: D<'a>, b: D<'a>| std::ptr::eq(a, b);
        match d.k {
            Dk::Group(g) => {
                if g.id == Some(id) {
                    self.g(g.force(true))
                } else {
                    let x = go(g.doc);
                    if same(x, g.doc) {
                        d
                    } else {
                        self.g(G { doc: x, ..g })
                    }
                }
            }
            Dk::Cat(p) => {
                let v = self.0.alloc_slice_fill_iter(p.iter().map(|x| go(x)));
                if v.iter().zip(p).all(|(a, b)| same(a, b)) {
                    d
                } else {
                    self.slice(v)
                }
            }
            Dk::IfBreak(x) => {
                let y = go(x);
                if same(x, y) { d } else { self.if_break(y) }
            }
            Dk::Indent(n, x) => {
                let y = go(x);
                if same(x, y) { d } else { self.indent(n, &[y]) }
            }
            Dk::AtLine(x) => {
                let y = go(x);
                if same(x, y) { d } else { self.at_line(y) }
            }
            Dk::AtCol(x) => {
                let y = go(x);
                if same(x, y) { d } else { self.at_col(y) }
            }
            Dk::Since { id: m, brk, flat } => self.since(m, go(brk), go(flat)),
            Dk::Short {
                max,
                short,
                long,
                exact,
            } => self.short(max, go(short), go(long), exact),
            Dk::ShortFirst { max, doc } => self.short_first(max, go(doc)),
            Dk::Fits {
                measure,
                flat,
                brk,
                with,
                last,
            } => self.fits_with(measure, go(flat), go(brk), with, last),
            Dk::Igb {
                id: i,
                brk,
                flat,
                und,
            } => self.igb(i, go(brk), go(flat), und.map(go)),
            _ => d,
        }
    }
}
