use crate::{
    failure::{Failure, Position},
    lexer::{Token, lex},
    syntax::{K, K::*, Span, Tree},
    tree::{is_comment, is_keyword, is_modifier},
};
type ParseResult<T = ()> = Result<T, usize>;
#[derive(Clone, Copy)]
struct Mark {
    index: usize,
    event: usize,
    raw: usize,
}
enum Event {
    Open(K, Span),
    Leaf(K, Span),
    End,
}
struct Parser<'a> {
    src: &'a str,
    script: bool,
    tokens: Vec<Token>,
    sig: Vec<usize>,
    i: usize,
    raw: usize,
    events: Vec<Event>,
    bodies: Vec<usize>,
    depth: usize,
}
pub fn parse(src: &str, script: bool) -> Result<Tree, Failure> {
    let error = |at: usize| {
        let s = &src[..at];
        Failure::Syntax(Position {
            line: s.matches('\n').count() + 1,
            column: s.rsplit('\n').next().unwrap().encode_utf16().count() + 1,
        })
    };
    if src.len() > u32::MAX as usize {
        return Err(Failure::Internal("file too large".into()));
    }
    let tokens = lex(src).map_err(error)?;
    let mut nesting = 0usize;
    for t in &tokens {
        match t.kind {
            LBRACE | LBRACKET | LPAR => {
                nesting += 1;
                if nesting > 192 {
                    return Err(error(t.start));
                }
            }
            RBRACE | RBRACKET | RPAR => nesting = nesting.saturating_sub(1),
            _ => (),
        }
    }
    let sig = tokens
        .iter()
        .enumerate()
        .filter(|(_, t)| t.kind != WHITE_SPACE && !is_comment(t.kind))
        .map(|(i, _)| i)
        .collect();
    let mut p = Parser {
        src,
        script,
        tokens,
        sig,
        i: 0,
        raw: 0,
        events: vec![],
        bodies: vec![],
        depth: 0,
    };
    p.file(script).map_err(error)?;
    p.trivia();
    let mut cursor = 0;
    let mut level = 0;
    let mut tree = Tree::new(src);
    let mut parent = tree.push(FILE, Span(0, src.len() as u32), None, false);
    for e in p.events {
        match e {
            Event::Open(k, s) => {
                level += 1;
                if level > 4096 {
                    return Err(error(s.0 as _));
                }
                parent = tree.push(k, s, Some(parent), false)
            }
            Event::Leaf(k, s) => {
                if s.0 != cursor {
                    return Err(Failure::Internal("non-contiguous token spans".into()));
                }
                cursor = s.1;
                tree.push(k, s, Some(parent), true);
            }
            Event::End => {
                level -= 1;
                tree.finish(parent);
                parent = tree
                    .parent(parent)
                    .ok_or_else(|| Failure::Internal("unmatched parser event".into()))?
            }
        }
    }
    if cursor as usize != src.len() || parent != 0 {
        return Err(Failure::Internal("unbalanced parser events".into()));
    }
    tree.finish(0);
    Ok(tree)
}
fn name(k: K) -> bool {
    k == IDENTIFIER
        || k == ERROR_KEYWORD
        || is_keyword(k)
            && !matches!(
                k,
                AS_KEYWORD
                    | AS_SAFE
                    | BREAK_KEYWORD
                    | CLASS_KEYWORD
                    | CONTINUE_KEYWORD
                    | DO_KEYWORD
                    | ELSE_KEYWORD
                    | FALSE_KEYWORD
                    | FOR_KEYWORD
                    | FUN_KEYWORD
                    | IF_KEYWORD
                    | IN_KEYWORD
                    | INTERFACE_KEYWORD
                    | IS_KEYWORD
                    | NOT_IN
                    | NOT_IS
                    | NULL_KEYWORD
                    | OBJECT_KEYWORD
                    | PACKAGE_KEYWORD
                    | RETURN_KEYWORD
                    | SUPER_KEYWORD
                    | THIS_KEYWORD
                    | THROW_KEYWORD
                    | TRUE_KEYWORD
                    | TRY_KEYWORD
                    | TYPE_ALIAS_KEYWORD
                    | TYPEOF_KEYWORD
                    | VAL_KEYWORD
                    | VAR_KEYWORD
                    | WHEN_KEYWORD
                    | WHILE_KEYWORD
            )
}
impl Parser<'_> {
    fn at(&self, i: usize) -> Token {
        self.sig.get(i).map_or(
            Token {
                kind: EOF,
                start: self.src.len(),
                end: self.src.len(),
            },
            |&j| self.tokens[j],
        )
    }
    fn k(&self) -> K {
        self.at(self.i).kind
    }
    fn next(&self) -> K {
        self.at(self.i + 1).kind
    }
    fn pos(&self) -> usize {
        self.at(self.i).start
    }
    fn nl(&self) -> bool {
        let end = self.sig.get(self.i).copied().unwrap_or(self.tokens.len());
        self.i > 0
            && self.tokens[self.sig[self.i - 1] + 1..end]
                .iter()
                .any(|t| t.kind == WHITE_SPACE && self.src[t.start..t.end].contains('\n'))
    }
    fn adjacent(&self) -> bool {
        self.i > 0 && self.at(self.i - 1).end == self.pos()
    }
    fn trivia(&mut self) {
        let end = self.sig.get(self.i).copied().unwrap_or(self.tokens.len());
        for t in &self.tokens[self.raw..end] {
            self.events
                .push(Event::Leaf(t.kind, Span(t.start as _, t.end as _)))
        }
        self.raw = end
    }
    fn here(&self) -> Mark {
        Mark {
            event: self.events.len(),
            index: self.i,
            raw: self.raw,
        }
    }
    fn mark(&mut self) -> Mark {
        self.trivia();
        self.here()
    }
    fn reset(&mut self, m: Mark) {
        self.events.truncate(m.event);
        self.i = m.index;
        self.raw = m.raw
    }
    fn before_trivia(&self, mut m: Mark) -> Mark {
        while m.event > 0
            && matches!(self.events[m.event-1],Event::Leaf(k,_) if is_comment(k)||k==WHITE_SPACE)
        {
            m.event -= 1
        }
        m
    }
    fn empty(&mut self, k: K) {
        let m = self.mark();
        let at = self.before_trivia(m).event;
        let p = if self.i == 0 {
            0
        } else {
            self.at(self.i - 1).end as _
        };
        self.events
            .splice(at..at, [Event::Open(k, Span(p, p)), Event::End]);
    }
    fn done(&mut self, m: Mark, k: K) {
        let decl = matches!(
            k,
            FUN | PROPERTY
                | CLASS
                | OBJECT_DECLARATION
                | TYPEALIAS
                | CLASS_INITIALIZER
                | SECONDARY_CONSTRUCTOR
                | ENUM_ENTRY
                | BACKING_FIELD
                | PROPERTY_ACCESSOR
        );
        self.close(m, k, decl || k == VALUE_PARAMETER, decl)
    }
    fn unbind(&mut self, m: &mut Mark) {
        let trivia =
            |e: &Event| matches!(*e, Event::Leaf(k, _) if is_comment(k) || k == WHITE_SPACE);
        while self.events.get(m.event).is_some_and(trivia) {
            m.event += 1
        }
        let mut j = m.event;
        while j > 0 && trivia(&self.events[j - 1]) {
            j -= 1
        }
        if j > 0
            && j < m.event
            && let Event::Open(k, span) = self.events[j - 1]
        {
            self.events.remove(j - 1);
            m.event -= 1;
            let start = self.at(m.index).start as _;
            self.events
                .insert(m.event, Event::Open(k, Span(start, span.1)))
        }
    }
    fn close(&mut self, mut m: Mark, k: K, docs: bool, comments: bool) {
        let mut a = self.at(m.index).start;
        self.unbind(&mut m);
        if docs {
            let mut j = m.event;
            let mut gap = false;
            while j > 0 {
                j -= 1;
                match self.events[j] {
                    Event::Leaf(DOC_COMMENT, span) => {
                        m.event = j;
                        a = span.0 as _;
                        break;
                    }
                    Event::Leaf(WHITE_SPACE, span) => {
                        gap |= self.src[span.0 as usize..span.1 as usize]
                            .matches('\n')
                            .count()
                            > 1
                    }
                    Event::Leaf(t, span) if is_comment(t) => {
                        if !gap
                            && comments
                            && (j == 0
                                || match self.events[j - 1] {
                                    Event::Leaf(WHITE_SPACE, s) => {
                                        self.src[s.0 as usize..s.1 as usize].contains('\n')
                                            || self.bodies.last() == Some(&m.index)
                                                && !matches!(self.events[j - 2], Event::Leaf(t, _) if is_comment(t))
                                    }
                                    Event::Leaf(t, _) => !is_comment(t),
                                    _ => true,
                                })
                        {
                            m.event = j;
                            a = span.0 as _
                        }
                    }
                    _ => break,
                }
            }
        }
        let b = if self.i > m.index {
            self.at(self.i - 1).end
        } else {
            a
        };
        self.events
            .insert(m.event, Event::Open(k, Span(a as _, b as _)));
        let mut j = self.events.len();
        while j > m.event + 1
            && matches!(self.events[j-1],Event::Leaf(t,_) if t==WHITE_SPACE||is_comment(t))
        {
            j -= 1
        }
        if docs && k != VALUE_PARAMETER || k == IMPORT_DIRECTIVE {
            let trailing_start = j;
            for x in trailing_start..self.events.len() {
                match self.events[x] {
                    Event::Leaf(WHITE_SPACE, s)
                        if !self.src[s.0 as usize..s.1 as usize].contains('\n') => {}
                    Event::Leaf(BLOCK_COMMENT | EOL_COMMENT, s) => {
                        j = x + 1;
                        if let Event::Open(_, ref mut span) = self.events[m.event] {
                            span.1 = s.1
                        }
                    }
                    _ => break,
                }
            }
        }
        if j > m.event + 1
            && let Event::End = self.events[j - 1]
        {
            let mut x = j - 1;
            while x > m.event {
                if let Event::Leaf(_, span) = self.events[x] {
                    if let Event::Open(_, ref mut parent) = self.events[m.event] {
                        parent.1 = parent.1.max(span.1)
                    }
                    break;
                }
                x -= 1
            }
        }
        self.events.insert(j, Event::End)
    }
    fn bump_as(&mut self, k: K) {
        self.trivia();
        let t = self.at(self.i);
        assert_ne!(t.kind, EOF);
        self.events
            .push(Event::Leaf(k, Span(t.start as _, t.end as _)));
        self.raw += 1;
        self.i += 1
    }
    fn bump(&mut self) {
        self.bump_as(self.k())
    }
    fn eat(&mut self, k: K) -> bool {
        if self.k() != k {
            return false;
        }
        self.bump();
        true
    }
    fn need(&mut self, k: K) -> ParseResult {
        if self.eat(k) { Ok(()) } else { Err(self.pos()) }
    }
    fn id(&mut self) -> ParseResult {
        if !name(self.k()) {
            return Err(self.pos());
        }
        self.bump_as(IDENTIFIER);
        Ok(())
    }
    fn reference(&mut self) -> ParseResult {
        let m = self.mark();
        self.id()?;
        self.done(m, REFERENCE_EXPRESSION);
        Ok(())
    }
    fn path(&mut self) -> ParseResult {
        let m = self.mark();
        self.reference()?;
        while self.k() == DOT && name(self.next()) {
            self.bump();
            self.reference()?;
            self.done(m, DOT_QUALIFIED_EXPRESSION)
        }
        Ok(())
    }
    fn file(&mut self, script: bool) -> ParseResult {
        if self.k() == AT && self.next() == FILE_KEYWORD {
            let a = self.mark();
            while self.k() == AT && self.next() == FILE_KEYWORD {
                self.annotation(false)?
            }
            self.done(a, FILE_ANNOTATION_LIST)
        }
        let m = self.mark();
        if self.eat(PACKAGE_KEYWORD) {
            self.path()?;
            self.eat(SEMICOLON);
            self.done(m, PACKAGE_DIRECTIVE)
        } else {
            self.empty(PACKAGE_DIRECTIVE)
        }
        let m = self.mark();
        while self.k() == IMPORT_KEYWORD {
            let a = self.mark();
            self.bump();
            self.path()?;
            if self.eat(DOT) {
                self.need(MUL)?
            } else if self.k() == AS_KEYWORD {
                let b = self.mark();
                self.bump();
                self.id()?;
                self.done(b, IMPORT_ALIAS)
            }
            self.eat(SEMICOLON);
            self.trivia();
            self.done(a, IMPORT_DIRECTIVE);
        }
        if self.i == m.index {
            self.empty(IMPORT_LIST)
        } else {
            self.done(m, IMPORT_LIST)
        }
        let a = self.mark();
        let mut at = self.before_trivia(a).event;
        if let Some(Event::Leaf(SHEBANG_COMMENT, _)) = self.events.get(at) {
            at += 1;
            if let Some(Event::Leaf(WHITE_SPACE, _)) = self.events.get(at) {
                at += 1
            }
        }
        let start = match self.events.get(at) {
            Some(Event::Leaf(_, span)) => span.0,
            _ => self
                .tokens
                .get(self.raw)
                .map_or(self.src.len() as _, |t| t.start as _),
        };
        while self.k() != EOF {
            if self.eat(SEMICOLON) {
                continue;
            }
            let b = self.mark();
            if !self.declaration(false, false)? {
                if !script {
                    return Err(self.pos());
                }
                self.expr(0, false)?;
                self.done(b, SCRIPT_INITIALIZER)
            }
        }
        if script {
            self.trivia();
            for k in [BLOCK, SCRIPT] {
                self.events
                    .insert(at, Event::Open(k, Span(start, self.src.len() as _)));
                self.events.push(Event::End)
            }
        }
        Ok(())
    }
    fn function_type_ahead(&self) -> bool {
        let mut depth = 0;
        for i in self.i..self.sig.len() {
            match self.at(i).kind {
                LPAR => depth += 1,
                RPAR => {
                    depth -= 1;
                    if depth == 0 {
                        return self.at(i + 1).kind == ARROW;
                    }
                }
                _ => (),
            }
        }
        false
    }
    fn annotation(&mut self, ty: bool) -> ParseResult {
        let m = self.mark();
        self.need(AT)?;
        if self.next() == COLON && name(self.k()) {
            let a = self.mark();
            self.bump();
            self.done(a, ANNOTATION_TARGET);
            self.bump()
        }
        let list = self.eat(LBRACKET);
        loop {
            let a = if list { self.mark() } else { m };
            let c = self.mark();
            self.user_type()?;
            self.done(c, TYPE_REFERENCE);
            self.done(c, CONSTRUCTOR_CALLEE);
            if self.k() == LPAR
                && !self.nl()
                && (!ty || self.adjacent())
                && !self.function_type_ahead()
            {
                self.args()?
            }
            self.done(a, ANNOTATION_ENTRY);
            if !list || self.k() == RBRACKET {
                break;
            }
        }
        if list {
            self.bump();
            self.done(m, ANNOTATION)
        }
        Ok(())
    }
    fn mods(&mut self) -> ParseResult {
        let m = self.mark();
        loop {
            let k = self.k();
            if k == CONTEXT_KEYWORD && self.next() == LPAR {
                self.contexts()?
            } else if k == AT {
                self.annotation(false)?
            } else if (is_modifier(k) || k == ERROR_KEYWORD)
                && (k != FUN_KEYWORD || self.next() == INTERFACE_KEYWORD)
                && !matches!(
                    self.next(),
                    COLON
                        | EQ
                        | RPAR
                        | RBRACKET
                        | LBRACE
                        | RBRACE
                        | SEMICOLON
                        | COMMA
                        | GT
                        | DOT
                        | LPAR
                        | EOF
                )
            {
                self.bump()
            } else {
                break;
            }
        }
        if self.i != m.index {
            self.done(m, MODIFIER_LIST)
        }
        Ok(())
    }
    fn contexts(&mut self) -> ParseResult {
        let a = self.mark();
        self.bump();
        self.bump();
        while self.k() != RPAR {
            let b = self.mark();
            let named = self.mods().is_ok() && name(self.k()) && self.next() == COLON;
            if !named {
                self.reset(b);
                while self.k() == AT {
                    self.annotation(false)?
                }
                if self.i > b.index {
                    self.done(b, MODIFIER_LIST)
                }
            }
            if named {
                self.id()?;
                self.bump()
            } else if self.next() == AT && self.at(self.i).end == self.at(self.i + 1).start {
                self.id()?;
                self.bump();
                self.done(b, LABEL);
                self.done(b, LABEL_QUALIFIER)
            }
            self.ty()?;
            self.done(
                b,
                if named {
                    VALUE_PARAMETER
                } else {
                    CONTEXT_RECEIVER
                },
            );
            if !self.eat(COMMA) {
                break;
            }
        }
        self.need(RPAR)?;
        self.done(a, CONTEXT_PARAMETER_LIST);
        Ok(())
    }
    fn user_type(&mut self) -> ParseResult {
        let m = self.mark();
        loop {
            self.reference()?;
            if self.k() == LT {
                self.types(false)?
            }
            self.done(m, USER_TYPE);
            if self.k() != DOT || !name(self.next()) {
                break;
            }
            self.bump()
        }
        Ok(())
    }
    fn types(&mut self, params: bool) -> ParseResult {
        let m = self.mark();
        self.need(LT)?;
        loop {
            let a = self.mark();
            if params {
                self.mods()?;
                self.id()?;
                if self.eat(COLON) {
                    self.ty()?
                }
            } else if !self.eat(MUL) {
                if matches!(self.k(), IN_KEYWORD | OUT_KEYWORD) && self.next() != GT {
                    let b = self.mark();
                    self.bump();
                    self.done(b, MODIFIER_LIST)
                }
                self.ty()?
            }
            self.done(
                a,
                if params {
                    TYPE_PARAMETER
                } else {
                    TYPE_PROJECTION
                },
            );
            if !self.eat(COMMA) || self.k() == GT {
                break;
            }
        }
        self.need(GT)?;
        self.done(
            m,
            if params {
                TYPE_PARAMETER_LIST
            } else {
                TYPE_ARGUMENT_LIST
            },
        );
        Ok(())
    }
    fn ty(&mut self) -> ParseResult {
        if self.depth >= 160 {
            return Err(self.pos());
        }
        self.depth += 1;
        let result = self.type_inner(false);
        self.depth -= 1;
        result
    }
    fn type_inner_unwrapped(&mut self) -> ParseResult {
        let m = self.mark();
        self.ty()?;
        self.events.remove(m.event);
        let end = self
            .events
            .iter()
            .rposition(|e| matches!(e, Event::End))
            .ok_or_else(|| self.pos())?;
        self.events.remove(end);
        Ok(())
    }
    fn type_inner(&mut self, operand: bool) -> ParseResult {
        let m = self.mark();
        while self.k() == AT
            || self.k() == SUSPEND_KEYWORD
                && (matches!(self.next(), LPAR | AT) || name(self.next()))
        {
            if self.k() == AT {
                self.annotation(true)?
            } else {
                self.bump()
            }
        }
        if self.i != m.index {
            self.done(m, MODIFIER_LIST)
        }
        let a = self.mark();
        if self.k() == CONTEXT_KEYWORD && self.next() == LPAR {
            self.contexts()?
        }
        let b = self.mark();
        if self.k() == LPAR {
            if self.function_type_ahead() {
                self.function_type(a)?
            } else {
                self.bump();
                self.type_inner_unwrapped()?;
                self.need(RPAR)?
            }
        } else if self.eat(DYNAMIC_KEYWORD) {
            self.done(b, DYNAMIC_TYPE)
        } else {
            self.user_type()?
        }
        if self.k() == SAFE_ACCESS && self.next() == LPAR {
            self.split_safe_access(self.i)
        }
        while self.eat(QUEST) {
            self.done(b, NULLABLE_TYPE)
        }
        if self.k() == DOT && self.next() == LPAR {
            self.done(b, TYPE_REFERENCE);
            self.done(b, FUNCTION_TYPE_RECEIVER);
            self.bump();
            self.function_type(a)?
        }
        while !operand && matches!(self.k(), AND | OR) {
            let op = self.k();
            self.done(a, TYPE_REFERENCE);
            while self.eat(op) {
                self.type_inner(true)?
            }
            self.done(
                a,
                if op == AND {
                    INTERSECTION_TYPE
                } else {
                    UNION_TYPE
                },
            )
        }
        self.done(m, TYPE_REFERENCE);
        Ok(())
    }
    fn function_type(&mut self, m: Mark) -> ParseResult {
        self.parameters(true, false)?;
        self.need(ARROW)?;
        self.ty()?;
        self.done(m, FUNCTION_TYPE);
        Ok(())
    }
    fn split_safe_access(&mut self, i: usize) {
        let j = self.sig[i];
        let t = self.tokens[j];
        let dot = t.start + 1;
        self.tokens[j] = Token {
            kind: QUEST,
            end: dot,
            ..t
        };
        self.tokens.insert(
            j + 1,
            Token {
                kind: DOT,
                start: dot,
                ..t
            },
        );
        for x in &mut self.sig[i + 1..] {
            *x += 1
        }
        self.sig.insert(i + 1, j + 1)
    }
    fn skip(&self, mut j: usize) -> usize {
        let mut level = 0;
        loop {
            match self.at(j).kind {
                LPAR | LBRACKET => level += 1,
                RPAR | RBRACKET => level -= 1,
                EOF => return j,
                _ => (),
            }
            j += 1;
            if level == 0 {
                return j;
            }
        }
    }
    fn receiver_parens(&self) -> bool {
        self.k() == LPAR && matches!(self.at(self.skip(self.i)).kind, DOT | SAFE_ACCESS | QUEST)
    }
    fn parameters(&mut self, types_only: bool, typed: bool) -> ParseResult {
        let m = self.mark();
        self.need(LPAR)?;
        while self.k() != RPAR {
            let a = self.mark();
            let mods = self.mods();
            if types_only && !(mods.is_ok() && name(self.k()) && self.next() == COLON) {
                self.reset(a);
                self.ty()?
            } else {
                mods?;
                if matches!(self.k(), VAL_KEYWORD | VAR_KEYWORD) {
                    self.bump()
                }
                self.id()?;
                if self.eat(COLON) {
                    self.ty()?
                } else if typed {
                    return Err(self.pos());
                }
                if self.eat(EQ) {
                    self.expr(0, true)?
                }
            }
            self.done(a, VALUE_PARAMETER);
            if !self.eat(COMMA) {
                break;
            }
        }
        self.need(RPAR)?;
        self.done(m, VALUE_PARAMETER_LIST);
        Ok(())
    }
    fn declaration(&mut self, member: bool, local: bool) -> ParseResult<bool> {
        let m = self.mark();
        if let Err(e) = self.mods() {
            if member {
                return Err(e);
            }
            self.reset(m);
            return Ok(false);
        }
        let comments = member || !local && !self.script;
        let en = (m.index..self.i).any(|j| self.at(j).kind == ENUM_KEYWORD);
        let k = self.k();
        if local && k == OBJECT_KEYWORD && matches!(self.next(), COLON | LBRACE) {
            self.reset(m);
            return Ok(false);
        }
        let kind = match k {
            CLASS_KEYWORD | INTERFACE_KEYWORD | OBJECT_KEYWORD => {
                self.bump();
                if k != OBJECT_KEYWORD || name(self.k()) {
                    self.id()?
                }
                if self.k() == LT {
                    self.types(true)?
                }
                if self.k() == LPAR
                    || self.k() == CONSTRUCTOR_KEYWORD
                    || self.k() == AT
                    || is_modifier(self.k())
                {
                    let a = self.mark();
                    self.mods()?;
                    if self.eat(CONSTRUCTOR_KEYWORD) || self.k() == LPAR {
                        self.parameters(false, true)?;
                        self.done(a, PRIMARY_CONSTRUCTOR)
                    } else {
                        self.reset(a)
                    }
                }
                self.supers()?;
                self.constraints()?;
                if self.k() == LBRACE {
                    self.class_body(en)?
                }
                if k == OBJECT_KEYWORD {
                    OBJECT_DECLARATION
                } else {
                    CLASS
                }
            }
            FUN_KEYWORD | VAL_KEYWORD | VAR_KEYWORD => {
                self.bump();
                if self.k() == LT {
                    self.types(true)?
                }
                if k != FUN_KEYWORD
                    && matches!(self.k(), LPAR | LBRACKET)
                    && !self.receiver_parens()
                {
                    self.destructure()?;
                    self.need(EQ)?;
                    self.expr(0, false)?;
                    self.trivia();
                    self.close(m, DESTRUCTURING_DECLARATION, true, comments);
                    return Ok(true);
                }
                if self.k() == AT
                    || matches!(self.next(), DOT | LT | SAFE_ACCESS | QUEST)
                    || self.receiver_parens()
                {
                    let mut j = self.i;
                    while self.at(j).kind == AT {
                        j += 1;
                        if self.at(j).kind == LBRACKET {
                            j = self.skip(j);
                            continue;
                        }
                        j += 1;
                        while matches!(self.at(j).kind, COLON | DOT) {
                            j += 2
                        }
                        if self.at(j).kind == LPAR && self.at(j - 1).end == self.at(j).start {
                            j = self.skip(j)
                        }
                    }
                    let first = j;
                    let mut level = 0;
                    let mut dot = None;
                    loop {
                        let t = self.at(j).kind;
                        if level == 0
                            && j > first
                            && matches!(
                                t,
                                LPAR | COLON
                                    | EQ
                                    | LBRACE
                                    | RBRACE
                                    | SEMICOLON
                                    | COMMA
                                    | BY_KEYWORD
                                    | FUN_KEYWORD
                                    | VAL_KEYWORD
                                    | VAR_KEYWORD
                            )
                        {
                            break;
                        }
                        if t == EOF {
                            break;
                        }
                        if level == 0 && matches!(t, DOT | SAFE_ACCESS) {
                            dot = Some(j)
                        }
                        match t {
                            LT | LPAR => level += 1,
                            GT | RPAR => level -= 1,
                            _ => (),
                        }
                        j += 1
                    }
                    if let Some(mut end) = dot {
                        if self.at(end).kind == SAFE_ACCESS {
                            self.split_safe_access(end);
                            end += 1
                        }
                        let mut j = self.i;
                        while j < end {
                            if self.at(j).kind == SAFE_ACCESS && self.at(j + 1).kind == LPAR {
                                self.split_safe_access(j);
                                end += 1
                            }
                            j += 1
                        }
                        let save = self.sig[end];
                        self.tokens[save].kind = EOF;
                        let result = self.ty();
                        self.tokens[save].kind = DOT;
                        result?;
                        if self.i != end {
                            return Err(self.pos());
                        }
                        self.bump()
                    }
                }
                let named = self.k() != LPAR || k != FUN_KEYWORD;
                if named {
                    self.id()?
                }
                if k == FUN_KEYWORD {
                    self.parameters(false, named)?
                }
                if self.eat(COLON) {
                    self.ty()?
                }
                self.constraints()?;
                let block = k == FUN_KEYWORD && self.k() == LBRACE;
                if block {
                    self.block()?
                } else if self.eat(EQ) {
                    self.expr(0, false)?
                } else if k != FUN_KEYWORD && self.k() == BY_KEYWORD {
                    let d = self.mark();
                    self.bump();
                    self.expr(0, false)?;
                    self.done(d, PROPERTY_DELEGATE)
                }
                let semicolon = !block && (!local || k == FUN_KEYWORD) && self.eat(SEMICOLON);
                if !local && k != FUN_KEYWORD && !(semicolon && self.nl()) {
                    let mut getter = false;
                    let mut setter = false;
                    loop {
                        let b = self.mark();
                        if self.mods().is_err() {
                            self.reset(b);
                            break;
                        }
                        if self.k() == FIELD_KEYWORD && matches!(self.next(), EQ | COLON) {
                            self.bump();
                            if self.eat(COLON) {
                                self.ty()?
                            }
                            if self.eat(EQ) {
                                self.expr(0, false)?
                            }
                            self.eat(SEMICOLON);
                            self.trivia();
                            self.done(b, BACKING_FIELD);
                            continue;
                        }
                        if self.next() == DOT
                            || self.k() == GET_KEYWORD && getter
                            || self.k() == SET_KEYWORD && setter
                            || !matches!(self.k(), GET_KEYWORD | SET_KEYWORD)
                            || self.k() == SET_KEYWORD
                                && self.next() == LPAR
                                && !name(self.at(self.i + 2).kind)
                                && self.at(self.i + 2).kind != AT
                        {
                            self.reset(b);
                            break;
                        }
                        getter |= self.k() == GET_KEYWORD;
                        setter |= self.k() == SET_KEYWORD;
                        self.bump();
                        if self.k() == LPAR {
                            self.parameters(false, false)?;
                            if self.eat(COLON) {
                                self.ty()?
                            }
                            if self.eat(EQ) {
                                self.expr(0, false)?;
                                self.eat(SEMICOLON);
                            } else if self.k() == LBRACE {
                                self.block()?
                            }
                        }
                        self.trivia();
                        self.done(b, PROPERTY_ACCESSOR)
                    }
                    let end = self.eat(SEMICOLON)
                        || self.at(self.i - 1).kind == SEMICOLON
                        || self.nl()
                        || matches!(self.k(), RBRACE | EOF);
                    if !end {
                        return Err(self.pos());
                    }
                }
                if k == FUN_KEYWORD { FUN } else { PROPERTY }
            }
            TYPE_ALIAS_KEYWORD => {
                self.bump();
                self.id()?;
                if self.k() == LT {
                    self.types(true)?
                }
                self.need(EQ)?;
                self.ty()?;
                self.eat(SEMICOLON);
                TYPEALIAS
            }
            INIT_KEYWORD if member => {
                self.bump();
                self.block()?;
                CLASS_INITIALIZER
            }
            CONSTRUCTOR_KEYWORD if member => {
                self.bump();
                self.parameters(false, true)?;
                if self.eat(COLON) {
                    let a = self.mark();
                    if !matches!(self.k(), THIS_KEYWORD | SUPER_KEYWORD) {
                        return Err(self.pos());
                    }
                    self.bump();
                    self.done(a, CONSTRUCTOR_DELEGATION_REFERENCE);
                    self.args()?;
                    self.done(a, CONSTRUCTOR_DELEGATION_CALL)
                }
                if self.k() == LBRACE {
                    self.block()?
                }
                SECONDARY_CONSTRUCTOR
            }
            _ => {
                self.reset(m);
                return Ok(false);
            }
        };
        self.trivia();
        self.close(m, kind, true, kind != PROPERTY || comments);
        Ok(true)
    }
    fn constraints(&mut self) -> ParseResult {
        if self.eat(WHERE_KEYWORD) {
            let m = self.mark();
            loop {
                let a = self.mark();
                self.reference()?;
                self.need(COLON)?;
                self.ty()?;
                self.done(a, TYPE_CONSTRAINT);
                if !self.eat(COMMA) {
                    break;
                }
            }
            self.done(m, TYPE_CONSTRAINT_LIST)
        }
        Ok(())
    }
    fn supers(&mut self) -> ParseResult {
        if self.eat(COLON) {
            let m = self.mark();
            loop {
                let a = self.mark();
                self.ty()?;
                let k = if self.k() == LPAR {
                    self.done(a, CONSTRUCTOR_CALLEE);
                    self.args()?;
                    SUPER_TYPE_CALL_ENTRY
                } else if self.eat(BY_KEYWORD) {
                    self.expression(0, false, false)?;
                    DELEGATED_SUPER_TYPE_ENTRY
                } else {
                    SUPER_TYPE_ENTRY
                };
                self.done(a, k);
                if !self.eat(COMMA) || self.k() == LBRACE {
                    break;
                }
            }
            self.done(m, SUPER_TYPE_LIST)
        }
        Ok(())
    }
    fn class_body(&mut self, en: bool) -> ParseResult {
        let m = self.mark();
        self.need(LBRACE)?;
        if en {
            while name(self.k()) || self.k() == AT {
                let a = self.mark();
                self.mods()?;
                self.id()?;
                if self.k() == LPAR {
                    let b = self.mark();
                    self.done(b, ENUM_ENTRY_SUPERCLASS_REFERENCE_EXPRESSION);
                    self.done(b, CONSTRUCTOR_CALLEE);
                    self.args()?;
                    self.done(b, SUPER_TYPE_CALL_ENTRY);
                    self.done(b, INITIALIZER_LIST)
                }
                if self.k() == LBRACE {
                    self.class_body(false)?
                }
                let comma = self.eat(COMMA);
                let last = self.eat(SEMICOLON) || !comma;
                self.trivia();
                self.done(a, ENUM_ENTRY);
                if last {
                    break;
                }
            }
            let last = self.at(self.i - 1).kind;
            if !matches!(last, LBRACE | SEMICOLON) && self.k() != RBRACE {
                return Err(self.pos());
            }
        }
        while self.k() != RBRACE {
            if self.k() == COMPANION_KEYWORD && self.next() == LBRACE {
                let a = self.mark();
                self.bump();
                self.done(a, MODIFIER_LIST);
                self.class_body(false)?;
                self.trivia();
                self.close(a, COMPANION_BLOCK, true, true);
                continue;
            }
            if !self.eat(SEMICOLON) && !self.declaration(true, false)? {
                return Err(self.pos());
            }
        }
        self.bump();
        self.done(m, CLASS_BODY);
        Ok(())
    }
    fn destructure(&mut self) -> ParseResult {
        let end = if self.eat(LBRACKET) {
            RBRACKET
        } else {
            self.need(LPAR)?;
            RPAR
        };
        while self.k() != end {
            let a = self.mark();
            self.mods()?;
            if matches!(self.k(), VAL_KEYWORD | VAR_KEYWORD) {
                self.bump()
            }
            self.id()?;
            if self.eat(COLON) {
                self.ty()?
            }
            if self.eat(EQ) {
                self.reference()?
            }
            self.done(a, DESTRUCTURING_DECLARATION_ENTRY);
            if !self.eat(COMMA) {
                break;
            }
        }
        self.need(end)
    }
    fn block(&mut self) -> ParseResult {
        let m = self.mark();
        self.need(LBRACE)?;
        self.statements()?;
        self.need(RBRACE)?;
        self.done(m, BLOCK);
        Ok(())
    }
    fn statement(&mut self) -> ParseResult {
        let m = self.mark();
        while self.k() == AT {
            self.annotation(false)?
        }
        if self.i > m.index && self.nl() {
            self.expr(0, false)?;
            self.done(m, ANNOTATED_EXPRESSION)
        } else {
            self.reset(m);
            self.expr(0, false)?
        }
        Ok(())
    }
    fn statements(&mut self) -> ParseResult {
        while self.k() != RBRACE {
            if self.eat(SEMICOLON) {
                continue;
            }
            if matches!(self.k(), LPAR | LBRACKET)
                && matches!(self.next(), VAL_KEYWORD | VAR_KEYWORD)
            {
                let a = self.mark();
                self.destructure()?;
                self.need(EQ)?;
                self.expr(0, false)?;
                self.trivia();
                self.close(a, DESTRUCTURING_DECLARATION, true, false)
            } else if !self.declaration(false, true)? {
                self.statement()?
            }
            if !self.nl() && !matches!(self.k(), SEMICOLON | RBRACE) {
                return Err(self.pos());
            }
        }
        Ok(())
    }
    fn args(&mut self) -> ParseResult {
        let m = self.mark();
        self.need(LPAR)?;
        while self.k() != RPAR {
            let a = self.mark();
            if name(self.k()) && self.next() == EQ {
                self.reference()?;
                self.done(a, VALUE_ARGUMENT_NAME);
                self.bump()
            }
            self.eat(MUL);
            self.expr(0, true)?;
            self.done(a, VALUE_ARGUMENT);
            if !self.eat(COMMA) {
                break;
            }
        }
        self.need(RPAR)?;
        self.done(m, VALUE_ARGUMENT_LIST);
        Ok(())
    }
    fn lambda_parameters(&mut self) -> ParseResult {
        while self.k() != ARROW {
            let b = self.mark();
            if matches!(self.k(), LPAR | LBRACKET) {
                self.destructure()?;
                self.done(b, DESTRUCTURING_DECLARATION)
            } else {
                self.id()?
            }
            if self.eat(COLON) {
                self.ty()?
            }
            self.done(b, VALUE_PARAMETER);
            if !self.eat(COMMA) {
                break;
            }
        }
        if self.k() == ARROW {
            Ok(())
        } else {
            Err(self.pos())
        }
    }
    fn braces(&mut self, block: bool) -> Result<bool, usize> {
        let start = self.here();
        let a = self.mark();
        while self.k() == AT {
            self.annotation(false)?
        }
        let b = self.mark();
        let label = name(self.k())
            && self.next() == AT
            && self.at(self.i).end == self.at(self.i + 1).start
            && self.at(self.i + 2).kind == LBRACE;
        if label {
            self.id()?;
            self.bump();
            self.done(b, LABEL);
            self.done(b, LABEL_QUALIFIER)
        } else if self.k() != LBRACE {
            self.reset(start);
            return Ok(false);
        }
        if block {
            self.block_or_lambda()?
        } else {
            self.lambda()?
        }
        if label {
            self.done(b, LABELED_EXPRESSION)
        }
        if b.index > a.index {
            self.done(a, ANNOTATED_EXPRESSION)
        }
        Ok(true)
    }
    fn block_or_lambda(&mut self) -> ParseResult {
        let m = self.mark();
        self.bump();
        let lambda = self.lambda_parameters().is_ok();
        self.reset(m);
        if lambda { self.lambda() } else { self.block() }
    }
    fn lambda(&mut self) -> ParseResult {
        let m = self.mark();
        self.need(LBRACE)?;
        let start = self.here();
        let a = self.mark();
        if self.lambda_parameters().is_ok() {
            self.done(a, VALUE_PARAMETER_LIST);
            self.bump()
        } else {
            self.reset(start)
        }
        let b = self.mark();
        let mut b = self.before_trivia(b);
        self.bodies.push(self.i);
        self.statements()?;
        self.bodies.pop();
        self.trivia();
        let start = self.at(b.index - 1).end;
        let end = if self.src[start..self.pos()].trim().is_empty() {
            start
        } else {
            self.pos()
        };
        if start == end {
            b.event = self.events.len()
        }
        self.events
            .insert(b.event, Event::Open(BLOCK, Span(start as _, end as _)));
        self.events.push(Event::End);
        self.need(RBRACE)?;
        self.done(m, FUNCTION_LITERAL);
        self.done(m, LAMBDA_EXPRESSION);
        Ok(())
    }
    fn string(&mut self) -> ParseResult {
        let m = self.mark();
        self.eat(STRING_PREFIX);
        self.bump();
        while self.k() != CLOSING_QUOTE {
            let a = self.mark();
            let k = match self.k() {
                REGULAR_STRING_PART => {
                    self.bump();
                    LITERAL_STRING_TEMPLATE_ENTRY
                }
                ESCAPE_SEQUENCE => {
                    self.bump();
                    ESCAPE_STRING_TEMPLATE_ENTRY
                }
                SHORT_TEMPLATE_ENTRY_START => {
                    self.bump();
                    if self.k() == THIS_KEYWORD {
                        let b = self.mark();
                        self.bump();
                        self.done(b, REFERENCE_EXPRESSION);
                        self.done(b, THIS_EXPRESSION)
                    } else {
                        self.reference()?
                    }
                    SHORT_STRING_TEMPLATE_ENTRY
                }
                LONG_TEMPLATE_ENTRY_START => {
                    self.bump();
                    self.expr(0, true)?;
                    self.need(LONG_TEMPLATE_ENTRY_END)?;
                    LONG_STRING_TEMPLATE_ENTRY
                }
                _ => return Err(self.pos()),
            };
            self.done(a, k)
        }
        self.bump();
        self.done(m, STRING_TEMPLATE);
        Ok(())
    }
    fn expr(&mut self, min: u8, joined: bool) -> ParseResult {
        self.expression(min, joined, true)
    }
    fn expression(&mut self, min: u8, joined: bool, lambda: bool) -> ParseResult {
        if self.depth >= 128 {
            return Err(self.pos());
        }
        self.depth += 1;
        let r = self.binary(min, joined, lambda);
        self.depth -= 1;
        r
    }
    fn binary(&mut self, min: u8, joined: bool, lambda: bool) -> ParseResult {
        let m = self.mark();
        self.atom(joined)?;
        self.suffix(m, joined, lambda)?;
        loop {
            let k = self.k();
            if !joined && self.nl() && !matches!(k, ANDAND | OROR | ELVIS | AS_KEYWORD | AS_SAFE) {
                break;
            }
            let prec = match k {
                EQ | PLUSEQ | MINUSEQ | MULTEQ | DIVEQ | PERCEQ => 1,
                OROR => 2,
                ANDAND => 3,
                EQEQ | EQEQEQ | EXCLEQ | EXCLEQEQEQ => 4,
                LT | GT | LTEQ | GTEQ => 5,
                IN_KEYWORD | NOT_IN | IS_KEYWORD | NOT_IS => 6,
                ELVIS => 7,
                k if name(k) => 8,
                RANGE | RANGE_UNTIL => 9,
                PLUS | MINUS => 10,
                MUL | DIV | PERC => 11,
                AS_KEYWORD | AS_SAFE => 12,
                _ => break,
            };
            if prec < min {
                break;
            }
            let op = self.mark();
            if prec == 8 {
                self.id()?
            } else {
                self.bump()
            }
            self.done(op, OPERATION_REFERENCE);
            let kind = if matches!(k, IS_KEYWORD | NOT_IS | AS_KEYWORD | AS_SAFE) {
                self.ty()?;
                if prec == 12 {
                    BINARY_WITH_TYPE
                } else {
                    IS_EXPRESSION
                }
            } else {
                self.expression(prec + 1, joined, lambda)?;
                BINARY_EXPRESSION
            };
            self.done(m, kind)
        }
        Ok(())
    }
    fn suffix(&mut self, m: Mark, joined: bool, lambda: bool) -> ParseResult {
        loop {
            let k = self.k();
            if !joined && self.nl() && !matches!(k, DOT | SAFE_ACCESS | ERROR_SAFE_ACCESS) {
                break;
            }
            match k {
                DOT | SAFE_ACCESS | ERROR_SAFE_ACCESS => {
                    self.bump();
                    let a = self.mark();
                    if self.k() == LPAR {
                        self.atom(joined)?
                    } else {
                        self.reference()?
                    }
                    self.call(a, joined, lambda)?;
                    self.done(
                        m,
                        if k == DOT {
                            DOT_QUALIFIED_EXPRESSION
                        } else {
                            SAFE_ACCESS_EXPRESSION
                        },
                    )
                }
                LBRACKET => {
                    let a = self.mark();
                    self.bump();
                    if self.k() == RBRACKET {
                        return Err(self.pos());
                    }
                    self.values(RBRACKET)?;
                    self.done(a, INDICES);
                    self.done(m, ARRAY_ACCESS_EXPRESSION)
                }
                QUEST if self.next() == COLONCOLON => self.bump(),
                COLONCOLON => {
                    self.bump();
                    if self.eat(CLASS_KEYWORD) {
                        self.done(m, CLASS_LITERAL_EXPRESSION)
                    } else {
                        self.reference()?;
                        self.done(m, CALLABLE_REFERENCE_EXPRESSION)
                    }
                }
                PLUSPLUS | MINUSMINUS | EXCLEXCL => {
                    let a = self.mark();
                    self.bump();
                    self.done(a, OPERATION_REFERENCE);
                    self.done(m, POSTFIX_EXPRESSION)
                }
                _ => {
                    if !self.call(m, joined, lambda)? {
                        break;
                    }
                }
            }
        }
        Ok(())
    }
    fn call(&mut self, m: Mark, joined: bool, lambda: bool) -> ParseResult<bool> {
        let i = self.i;
        if self.k() == LT {
            let a = self.mark();
            if self.types(false).is_err() || name(self.k()) && self.next() != AT && !self.nl() {
                self.reset(a);
                return Ok(false);
            }
        }
        if self.k() == LPAR && (joined || !self.nl()) {
            self.args()?
        }
        while lambda && (self.i != i || joined || !self.nl()) {
            let start = self.here();
            let a = self.mark();
            if !self.braces(false)? {
                self.reset(start);
                break;
            }
            self.done(a, LAMBDA_ARGUMENT)
        }
        if i != self.i {
            self.done(m, CALL_EXPRESSION)
        }
        Ok(i != self.i)
    }
    fn values(&mut self, end: K) -> ParseResult {
        while self.k() != end {
            self.expr(0, true)?;
            if !self.eat(COMMA) {
                break;
            }
        }
        self.need(end)
    }
    fn atom(&mut self, joined: bool) -> ParseResult {
        let m = self.mark();
        let k = self.k();
        if k == CONTEXT_KEYWORD && self.next() == LPAR && self.declaration(false, true)? {
            return Ok(());
        }
        let kind = match k {
            INTEGER_LITERAL | FLOAT_LITERAL | CHARACTER_LITERAL | TRUE_KEYWORD | FALSE_KEYWORD
            | NULL_KEYWORD => {
                self.bump();
                match k {
                    INTEGER_LITERAL => INTEGER_CONSTANT,
                    FLOAT_LITERAL => FLOAT_CONSTANT,
                    CHARACTER_LITERAL => CHARACTER_CONSTANT,
                    NULL_KEYWORD => NULL,
                    _ => BOOLEAN_CONSTANT,
                }
            }
            STRING_PREFIX | OPEN_QUOTE => return self.string(),
            LBRACE => return self.lambda(),
            LPAR => {
                self.bump();
                self.expr(0, true)?;
                self.need(RPAR)?;
                PARENTHESIZED
            }
            LBRACKET => {
                self.bump();
                self.values(RBRACKET)?;
                COLLECTION_LITERAL_EXPRESSION
            }
            EXCLEXCL => {
                let i = self.pos();
                self.trivia();
                self.i += 1;
                self.raw += 1;
                self.events
                    .push(Event::Leaf(EXCL, Span(i as _, (i + 1) as _)));
                self.events.insert(
                    m.event,
                    Event::Open(OPERATION_REFERENCE, Span(i as _, (i + 1) as _)),
                );
                self.events.push(Event::End);
                let inner = self.events.len();
                self.events.push(Event::Open(
                    OPERATION_REFERENCE,
                    Span((i + 1) as _, (i + 2) as _),
                ));
                self.events
                    .push(Event::Leaf(EXCL, Span((i + 1) as _, (i + 2) as _)));
                self.events.push(Event::End);
                self.expr(13, joined)?;
                self.events.insert(
                    inner,
                    Event::Open(
                        PREFIX_EXPRESSION,
                        Span((i + 1) as _, self.at(self.i - 1).end as _),
                    ),
                );
                self.events.push(Event::End);
                PREFIX_EXPRESSION
            }
            PLUS | MINUS | EXCL | MINUSMINUS | PLUSPLUS => {
                self.bump();
                self.done(m, OPERATION_REFERENCE);
                self.expr(13, joined)?;
                PREFIX_EXPRESSION
            }
            COLONCOLON => {
                self.bump();
                self.reference()?;
                CALLABLE_REFERENCE_EXPRESSION
            }
            THIS_KEYWORD | SUPER_KEYWORD | RETURN_KEYWORD | BREAK_KEYWORD | CONTINUE_KEYWORD
            | THROW_KEYWORD => {
                self.bump();
                if matches!(k, THIS_KEYWORD | SUPER_KEYWORD) {
                    self.done(m, REFERENCE_EXPRESSION);
                    if k == SUPER_KEYWORD && self.eat(LT) {
                        self.ty()?;
                        self.need(GT)?
                    }
                }
                if k != THROW_KEYWORD && self.k() == AT && !self.nl() {
                    if !self.adjacent() {
                        return Err(self.pos());
                    }
                    let a = self.mark();
                    self.bump();
                    self.id()?;
                    self.done(a, LABEL);
                    self.done(a, LABEL_QUALIFIER)
                }
                if k == THROW_KEYWORD
                    || k == RETURN_KEYWORD
                        && (joined || !self.nl())
                        && !matches!(
                            self.k(),
                            RBRACE
                                | RPAR
                                | RBRACKET
                                | COMMA
                                | SEMICOLON
                                | EOF
                                | ELSE_KEYWORD
                                | LONG_TEMPLATE_ENTRY_END
                        )
                {
                    self.expr(0, joined)?
                }
                match k {
                    THIS_KEYWORD => THIS_EXPRESSION,
                    SUPER_KEYWORD => SUPER_EXPRESSION,
                    RETURN_KEYWORD => RETURN,
                    BREAK_KEYWORD => BREAK,
                    CONTINUE_KEYWORD => CONTINUE,
                    _ => THROW,
                }
            }
            IF_KEYWORD => {
                self.bump();
                self.condition()?;
                self.body(THEN)?;
                if self.k() == ELSE_KEYWORD && self.next() != ARROW {
                    self.bump();
                    self.body(ELSE)?
                }
                IF
            }
            WHEN_KEYWORD => return self.when_expr(),
            WHILE_KEYWORD => {
                self.bump();
                self.condition()?;
                self.body(BODY)?;
                WHILE
            }
            DO_KEYWORD => {
                self.bump();
                self.body(BODY)?;
                self.need(WHILE_KEYWORD)?;
                self.condition()?;
                DO_WHILE
            }
            FOR_KEYWORD => {
                self.bump();
                self.need(LPAR)?;
                let a = self.mark();
                if matches!(self.k(), LPAR | LBRACKET) {
                    self.destructure()?;
                    self.done(a, DESTRUCTURING_DECLARATION)
                } else {
                    if self.next() != IN_KEYWORD {
                        self.mods()?
                    }
                    self.id()?;
                    if self.eat(COLON) {
                        self.ty()?
                    }
                }
                self.done(a, VALUE_PARAMETER);
                self.need(IN_KEYWORD)?;
                let b = self.mark();
                self.expr(0, true)?;
                self.done(b, LOOP_RANGE);
                self.need(RPAR)?;
                self.body(BODY)?;
                FOR
            }
            TRY_KEYWORD => {
                self.bump();
                self.block()?;
                if !matches!(self.k(), CATCH_KEYWORD | FINALLY_KEYWORD) {
                    return Err(self.pos());
                }
                while self.k() == CATCH_KEYWORD {
                    let a = self.mark();
                    self.bump();
                    self.parameters(false, false)?;
                    self.block()?;
                    self.done(a, CATCH)
                }
                if self.k() == FINALLY_KEYWORD {
                    let a = self.mark();
                    self.bump();
                    self.block()?;
                    self.done(a, FINALLY)
                }
                TRY
            }
            OBJECT_KEYWORD => {
                self.bump();
                self.supers()?;
                self.class_body(false)?;
                self.close(m, OBJECT_DECLARATION, false, false);
                OBJECT_LITERAL
            }
            FUN_KEYWORD => {
                self.declaration(false, false)?;
                return Ok(());
            }
            AT => {
                while self.k() == AT {
                    self.annotation(false)?
                }
                if self.k() == FUN_KEYWORD {
                    self.reset(m);
                    self.declaration(false, true)?;
                    return Ok(());
                }
                self.expr(13, joined)?;
                ANNOTATED_EXPRESSION
            }
            x if name(x)
                && self.next() == AT
                && self.at(self.i).end == self.at(self.i + 1).start =>
            {
                self.id()?;
                self.bump();
                self.done(m, LABEL);
                self.done(m, LABEL_QUALIFIER);
                self.expr(13, joined)?;
                LABELED_EXPRESSION
            }
            _ => return self.reference(),
        };
        self.done(m, kind);
        Ok(())
    }
    fn condition(&mut self) -> ParseResult {
        self.need(LPAR)?;
        let a = self.mark();
        self.expr(0, true)?;
        self.done(a, CONDITION);
        self.need(RPAR)
    }
    fn body(&mut self, k: K) -> ParseResult {
        let a = self.mark();
        if self.k() != SEMICOLON && (k != THEN || self.k() != ELSE_KEYWORD) && !self.braces(true)? {
            self.statement()?
        }
        if k == THEN && self.k() == SEMICOLON && self.next() == ELSE_KEYWORD {
            self.bump()
        }
        self.done(a, k);
        Ok(())
    }
    fn when_expr(&mut self) -> ParseResult {
        let m = self.mark();
        self.bump();
        if self.eat(LPAR) {
            if !matches!(self.k(), VAL_KEYWORD | AT) || !self.declaration(false, true)? {
                self.expr(0, true)?
            }
            self.need(RPAR)?
        }
        self.need(LBRACE)?;
        while self.k() != RBRACE {
            let a = self.mark();
            if !self.eat(ELSE_KEYWORD) {
                loop {
                    let b = self.mark();
                    let k = match self.k() {
                        IS_KEYWORD | NOT_IS => {
                            self.bump();
                            self.ty()?;
                            WHEN_CONDITION_IS_PATTERN
                        }
                        IN_KEYWORD | NOT_IN => {
                            self.bump();
                            self.done(b, OPERATION_REFERENCE);
                            self.expr(0, false)?;
                            WHEN_CONDITION_IN_RANGE
                        }
                        _ => {
                            self.expr(0, false)?;
                            WHEN_CONDITION_EXPRESSION
                        }
                    };
                    self.done(b, k);
                    if !self.eat(COMMA) || self.k() == ARROW {
                        break;
                    }
                }
            }
            if self.k() == IF_KEYWORD {
                let g = self.mark();
                self.bump();
                self.expr(0, false)?;
                self.done(g, WHEN_ENTRY_GUARD)
            }
            self.need(ARROW)?;
            if !self.braces(true)? {
                self.statement()?
            }
            self.done(a, WHEN_ENTRY);
            self.eat(SEMICOLON);
        }
        self.bump();
        self.done(m, WHEN);
        Ok(())
    }
}
