use crate::{doc::*, text::width};
const FLAT: u8 = 1;
const BREAK: u8 = 2;

pub struct Printer<'a> {
    max: i32,
    pub modes: Vec<u8>,
    marks: Vec<i32>,
    pub out: String,
    lines: i32,
    column: i32,
    pending_indent: i32,
    line_indent: i32,
    line_start: usize,
    docs: Vec<(D<'a>, i32, bool)>,
    pending: Vec<(D<'a>, bool)>,
}
impl<'a> Printer<'a> {
    pub fn new(max: i32, groups: u32, marks: u32, capacity: usize) -> Self {
        Printer {
            max,
            modes: vec![0; groups as usize],
            marks: vec![-1; marks as usize],
            out: String::with_capacity(capacity),
            lines: 0,
            column: 0,
            pending_indent: 0,
            line_indent: 0,
            line_start: 0,
            docs: Vec::with_capacity(256),
            pending: Vec::with_capacity(256),
        }
    }
    pub fn broke(&self, id: Gid) -> bool {
        self.modes[id as usize] == BREAK
    }
    #[inline]
    fn any(&self, with: Option<Gid>) -> bool {
        with.is_some_and(|w| self.broke(w))
    }
    fn since(&self, id: u32) -> bool {
        let m = self.marks[id as usize];
        m >= 0 && m < self.lines
    }
    fn width_left(&self) -> i32 {
        self.max - self.column.max(self.pending_indent)
    }

    pub fn print(&mut self, doc: D<'a>) {
        self.docs.push((doc, 0, true));
        while let Some((cur, indent, br)) = self.docs.pop() {
            match cur.k {
                Dk::Cat(p) => self.docs.extend(p.iter().rev().map(|&d| (d, indent, br))),
                Dk::Text(s) => {
                    if !s.is_empty() {
                        self.write_indent();
                        self.out.push_str(s);
                        self.column += cur.width
                    }
                }
                Dk::Line(s) => {
                    if br {
                        self.newline(indent)
                    } else if !s.is_empty() {
                        self.write_indent();
                        self.out.push_str(s);
                        self.column += cur.width
                    }
                }
                Dk::Group(g) => {
                    let flat = !self.any(g.with)
                        && (!br
                            || (!cur.hard
                                && self.fits(
                                    g.doc,
                                    true,
                                    self.width_left(),
                                    g.last,
                                    g.aligned.map_or(MAX, |a| indent + a),
                                )));
                    if let Some(id) = g.id {
                        self.modes[id as usize] = if flat { FLAT } else { BREAK }
                    }
                    self.docs.push((g.doc, indent, !flat));
                }
                Dk::Indent(n, d) => self.docs.push((d, indent + n, br)),
                Dk::Hard => self.newline(indent),
                Dk::Igb { id, brk, flat, .. } => {
                    self.docs
                        .push((if self.broke(id) { brk } else { flat }, indent, br))
                }
                Dk::Fits {
                    measure,
                    flat,
                    brk,
                    with,
                    ..
                } => {
                    let f =
                        !self.any(with) && self.fits(measure, false, self.width_left(), false, MAX);
                    self.docs.push((if f { flat } else { brk }, indent, br));
                }
                Dk::IfBreak(d) => {
                    if br {
                        self.docs.push((d, indent, true))
                    }
                }
                Dk::Verb(s) => {
                    if !s.is_empty() {
                        self.write_indent();
                        self.out.push_str(s);
                        match s.rfind('\n') {
                            None => self.column += cur.width,
                            Some(i) => {
                                self.lines += s.bytes().filter(|&b| b == b'\n').count() as i32;
                                self.column = width(&s[i + 1..]);
                                self.line_start = self.out.len() - (s.len() - i - 1)
                            }
                        }
                    }
                }
                Dk::Mark(id) => self.marks[id as usize] = self.lines,
                Dk::Since { id, brk, flat } => {
                    self.docs
                        .push((if self.since(id) { brk } else { flat }, indent, br))
                }
                Dk::AtLine(d) => {
                    let i = if self.line_start == self.out.len() {
                        self.pending_indent
                    } else {
                        self.out.as_bytes()[self.line_start..]
                            .iter()
                            .take_while(|&&b| b == b' ')
                            .count() as i32
                    };
                    self.docs.push((d, i, br));
                }
                Dk::AtCol(d) => self
                    .docs
                    .push((d, self.column.max(self.pending_indent), br)),
                Dk::Short {
                    max, short, long, ..
                } => self.docs.push((
                    if self.pending_indent == 0 && self.column - self.line_indent <= max {
                        short
                    } else {
                        long
                    },
                    indent,
                    br,
                )),
                Dk::ShortFirst { doc, .. } => self.docs.push((doc, indent, br)),
                Dk::FirstLineEnd | Dk::AlignedEnd => {}
            }
        }
    }
    #[inline]
    fn write_indent(&mut self) {
        if self.pending_indent > 0 {
            const SP: &str = "                                                                                                                                ";
            let mut n = self.pending_indent as usize;
            while n > 0 {
                let k = n.min(SP.len());
                self.out.push_str(&SP[..k]);
                n -= k
            }
            self.column = self.pending_indent;
            self.pending_indent = 0;
        }
    }
    fn newline(&mut self, indent: i32) {
        let n = self.out.trim_end_matches(' ').len();
        self.out.truncate(n);
        self.out.push('\n');
        self.lines += 1;
        self.line_start = self.out.len();
        self.column = 0;
        self.pending_indent = indent;
        self.line_indent = indent;
    }
    #[inline]
    fn leaves_short(&self, remaining: i32, first: i32) -> bool {
        self.max - remaining - self.line_indent <= first
    }

    fn fits(&mut self, doc: D<'a>, rest: bool, width: i32, last: bool, aligned_limit: i32) -> bool {
        let base = self.pending.len();
        let r = self.measure(doc, base, rest, width, last, aligned_limit);
        self.pending.truncate(base);
        r
    }
    fn measure(
        &mut self,
        doc: D<'a>,
        base: usize,
        rest: bool,
        width_: i32,
        last: bool,
        aligned_limit: i32,
    ) -> bool {
        let mut remaining = width_;
        let mut first: Option<i32> = None;
        let mut aligned: Option<i32> = None;
        self.pending.push((doc, false));
        let mut rest_i = if rest {
            self.docs.len() as isize - 1
        } else {
            -1
        };
        while remaining >= 0 {
            if self.pending.len() == base {
                if rest_i < 0 {
                    return true;
                }
                let (d, _, b) = self.docs[rest_i as usize];
                self.pending.push((d, b));
                rest_i -= 1;
            }
            let (cur, br) = self.pending.pop().unwrap();
            if cur.plain && (!br || cur.is_flat) {
                remaining -= cur.width;
                continue;
            }
            match cur.k {
                Dk::FirstLineEnd => {
                    if let Some(f) = first
                        && !self.leaves_short(remaining, f)
                    {
                        return false;
                    }
                    first = None
                }
                Dk::AlignedEnd => aligned = None,
                Dk::Cat(p) => self.pending.extend(p.iter().rev().map(|&d| (d, br))),
                Dk::Text(_) => remaining -= cur.width,
                Dk::Line(_) => {
                    if br {
                        return first.is_none_or(|f| self.leaves_short(remaining, f));
                    } else {
                        remaining -= cur.width
                    }
                }
                Dk::Group(g) => {
                    let b = if cur.hard || self.any(g.with) {
                        true
                    } else if g.last {
                        false
                    } else {
                        br
                    };
                    self.pending.push((g.doc, b))
                }
                Dk::Indent(_, d) | Dk::AtLine(d) => self.pending.push((d, br)),
                Dk::Hard => match aligned {
                    None => return first.is_none_or(|f| self.leaves_short(remaining, f)),
                    Some(col) => {
                        if let Some(f) = first
                            && !self.leaves_short(remaining, f)
                        {
                            return false;
                        }
                        first = None;
                        remaining = self.max - col
                    }
                },
                Dk::Igb { id, brk, flat, und } => {
                    self.pending.push(match self.modes[id as usize] {
                        BREAK => (brk, br),
                        FLAT => (flat, br),
                        _ => match und {
                            None => (flat, false),
                            Some(u) => (u, br),
                        },
                    })
                }
                Dk::Fits {
                    measure,
                    flat,
                    brk,
                    with,
                    last: l,
                } => {
                    if self.any(with) {
                        self.pending.push((brk, br))
                    } else if (l && !last) || self.fits(measure, false, remaining, false, MAX) {
                        self.pending.push((flat, br))
                    } else if !br {
                        return false;
                    } else {
                        self.pending.push((brk, true))
                    }
                }
                Dk::IfBreak(d) => {
                    if br {
                        self.pending.push((d, true))
                    }
                }
                Dk::Verb(s) => match s.find('\n') {
                    Some(i) => {
                        let w = width(&s[..i]);
                        return remaining >= w
                            && first.is_none_or(|f| self.leaves_short(remaining - w, f));
                    }
                    None => remaining -= cur.width,
                },
                Dk::Mark(_) => {}
                Dk::Since { id, brk, flat } => self
                    .pending
                    .push((if self.since(id) { brk } else { flat }, br)),
                Dk::AtCol(d) => {
                    let col = self.max - remaining;
                    if aligned.is_none() && col > aligned_limit {
                        aligned = Some(col);
                        self.pending.push((&ALIGNED_END, br))
                    }
                    self.pending.push((d, br));
                }
                Dk::Short {
                    max,
                    short,
                    long,
                    exact,
                } => self.pending.push((
                    if exact && self.max - remaining - self.line_indent <= max {
                        short
                    } else {
                        long
                    },
                    br,
                )),
                Dk::ShortFirst { max, doc } => {
                    if first.is_none() {
                        first = Some(max);
                        self.pending.push((&FIRST_LINE_END, br));
                        self.pending.push((doc, false))
                    } else {
                        self.pending.push((doc, br))
                    }
                }
            }
        }
        false
    }
}
