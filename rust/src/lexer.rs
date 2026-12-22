use crate::syntax::{K, K::*};
#[derive(Clone, Copy)]
pub struct Token {
    pub kind: K,
    pub start: usize,
    pub end: usize,
}
pub fn lex(src: &str) -> Result<Vec<Token>, usize> {
    let mut lexer = Lexer {
        src,
        pos: 0,
        out: Vec::new(),
    };
    lexer.code(0)?;
    Ok(lexer.out)
}
struct Lexer<'a> {
    src: &'a str,
    pos: usize,
    out: Vec<Token>,
}
fn letter(c: char) -> bool {
    c == '_' || c.is_alphabetic()
}
fn name(c: char) -> bool {
    letter(c) || c.is_numeric()
}
impl Lexer<'_> {
    fn rest(&self) -> &str {
        &self.src[self.pos..]
    }
    fn take(&mut self, k: K, n: usize) {
        let start = self.pos;
        self.pos += n;
        self.out.push(Token {
            kind: k,
            start,
            end: self.pos,
        })
    }
    fn code(&mut self, depth: usize) -> Result<(), usize> {
        if depth > 64 {
            return Err(self.pos);
        }
        let mut braces = 0;
        while self.pos < self.src.len() {
            let s = self.rest();
            let c = s.chars().next().unwrap();
            if c == '}' && depth > 0 && braces == 0 {
                self.take(LONG_TEMPLATE_ENTRY_END, 1);
                return Ok(());
            }
            if c == '{' {
                braces += 1
            } else if c == '}' {
                braces -= 1
            }
            if c.is_whitespace() {
                self.take(WHITE_SPACE, s.len() - s.trim_start().len());
                continue;
            }
            if s.starts_with("//") || self.pos == 0 && s.starts_with("#!") {
                self.take(
                    if c == '#' {
                        SHEBANG_COMMENT
                    } else {
                        EOL_COMMENT
                    },
                    s.find('\n').unwrap_or(s.len()),
                );
                continue;
            }
            if s.starts_with("/*") {
                let mut i = 2;
                let mut level = 1;
                while level > 0 {
                    match s.as_bytes().get(i..i + 2) {
                        Some(b"/*") => {
                            level += 1;
                            i += 2
                        }
                        Some(b"*/") => {
                            level -= 1;
                            i += 2
                        }
                        None => return Err(self.pos),
                        _ => i += 1,
                    }
                }
                self.take(
                    if s.starts_with("/**") && i > 4 {
                        DOC_COMMENT
                    } else {
                        BLOCK_COMMENT
                    },
                    i,
                );
                continue;
            }
            if c == '"' {
                self.string(depth, 1)?;
                continue;
            }
            if c == '\u{60}' || c == '\'' {
                let mut slash = false;
                let mut size = None;
                for (i, x) in s.char_indices().skip(1) {
                    if x == '\n' {
                        break;
                    }
                    if x == c && !slash {
                        size = Some(i + 1);
                        break;
                    }
                    slash = x == '\\' && !slash && c == '\''
                }
                self.take(
                    if c == '\'' {
                        CHARACTER_LITERAL
                    } else {
                        IDENTIFIER
                    },
                    size.ok_or(self.pos)?,
                );
                continue;
            }
            if c == '$' {
                let n = s.bytes().take_while(|b| *b == 36).count();
                if s[n..].starts_with('"') {
                    self.take(STRING_PREFIX, n);
                    self.string(depth, n)?;
                    continue;
                }
            }
            if s.starts_with("?::") {
                self.take(QUEST, 1);
                continue;
            }
            if letter(c) {
                let n = s.find(|x| !name(x)).unwrap_or(s.len());
                let w = &s[..n];
                if w == "as" && s[n..].starts_with('?') {
                    self.take(AS_SAFE, n + 1)
                } else {
                    self.take(keyword(w), n)
                }
                continue;
            }
            if c.is_ascii_digit() || c == '.' && s.as_bytes().get(1).is_some_and(u8::is_ascii_digit)
            {
                let bytes = s.as_bytes();
                let hex = s.starts_with("0x") || s.starts_with("0X");
                let bin = s.starts_with("0b") || s.starts_with("0B");
                let mut i = if hex || bin { 2 } else { 0 };
                let mut float = false;
                while bytes.get(i).is_some_and(|b| {
                    *b == b'_' || b.is_ascii_digit() || hex && b.is_ascii_hexdigit()
                }) {
                    i += 1
                }
                if !hex && !bin {
                    if bytes.get(i) == Some(&b'.')
                        && bytes.get(i + 1).is_some_and(u8::is_ascii_digit)
                    {
                        float = true;
                        i += 1;
                        while bytes
                            .get(i)
                            .is_some_and(|b| b.is_ascii_digit() || *b == b'_')
                        {
                            i += 1
                        }
                    }
                    if matches!(bytes.get(i), Some(b'e' | b'E')) {
                        float = true;
                        i += 1;
                        if matches!(bytes.get(i), Some(b'+' | b'-')) {
                            i += 1
                        }
                        while bytes
                            .get(i)
                            .is_some_and(|b| b.is_ascii_digit() || *b == b'_')
                        {
                            i += 1
                        }
                    }
                    if matches!(bytes.get(i), Some(b'f' | b'F')) {
                        float = true;
                        i += 1
                    }
                }
                if !float {
                    if matches!(bytes.get(i), Some(b'u' | b'U')) {
                        i += 1
                    }
                    if matches!(bytes.get(i), Some(b'l' | b'L')) {
                        i += 1
                    }
                }
                self.take(
                    if float {
                        FLOAT_LITERAL
                    } else {
                        INTEGER_LITERAL
                    },
                    i,
                );
                continue;
            }
            let Some(&(op, k)) = OPS.iter().find(|(op, _)| {
                s.starts_with(op)
                    && (!matches!(*op, "!in" | "!is") || !s[op.len()..].starts_with(name))
            }) else {
                return Err(self.pos);
            };
            self.take(k, op.len())
        }
        if depth > 0 { Err(self.pos) } else { Ok(()) }
    }
    fn string(&mut self, depth: usize, dollars: usize) -> Result<(), usize> {
        let raw = self.rest().starts_with("\"\"\"");
        let q = if raw { 3 } else { 1 };
        self.take(OPEN_QUOTE, q);
        loop {
            let s = self.rest();
            if s.is_empty() || !raw && s.starts_with('\n') {
                return Err(self.pos);
            }
            if s.starts_with('"') {
                let n = s.bytes().take_while(|&b| b == 34).count();
                if n >= q {
                    if raw && n > q {
                        self.take(REGULAR_STRING_PART, n - q)
                    }
                    self.take(CLOSING_QUOTE, q);
                    return Ok(());
                }
                self.take(REGULAR_STRING_PART, n);
                continue;
            }
            if !raw && s.starts_with('\\') {
                let n = s[1..].chars().next().ok_or(self.pos)?.len_utf8();
                self.take(ESCAPE_SEQUENCE, 1 + n);
                continue;
            }
            let d = s.bytes().take_while(|b| *b == 36).count();
            if d > dollars {
                self.take(REGULAR_STRING_PART, d - dollars);
                continue;
            }
            if d == dollars && s[d..].starts_with('{') {
                self.take(LONG_TEMPLATE_ENTRY_START, d + 1);
                self.code(depth + 1)?;
                continue;
            }
            if d == dollars && s[d..].starts_with(letter) {
                let n = s[d..].find(|x| !name(x)).unwrap_or(s.len() - d);
                let k = if &s[d..d + n] == "this" {
                    THIS_KEYWORD
                } else {
                    IDENTIFIER
                };
                self.take(SHORT_TEMPLATE_ENTRY_START, d);
                self.take(k, n);
                continue;
            }
            let n = s
                .char_indices()
                .skip(1)
                .find(|(_, x)| matches!(x, '"' | '$' | '\n') || !raw && *x == '\\')
                .map_or(s.len(), |(i, _)| i);
            self.take(REGULAR_STRING_PART, n)
        }
    }
}
const OPS: &[(&str, K)] = &[
    ("===", EQEQEQ),
    ("!==", EXCLEQEQEQ),
    ("..<", RANGE_UNTIL),
    ("!in", NOT_IN),
    ("!is", NOT_IS),
    ("++", PLUSPLUS),
    ("--", MINUSMINUS),
    ("?.", SAFE_ACCESS),
    ("|.", ERROR_SAFE_ACCESS),
    ("?:", ELVIS),
    ("!!", EXCLEXCL),
    ("::", COLONCOLON),
    ("..", RANGE),
    ("<=", LTEQ),
    (">=", GTEQ),
    ("==", EQEQ),
    ("!=", EXCLEQ),
    ("&&", ANDAND),
    ("||", OROR),
    ("->", ARROW),
    ("=>", DOUBLE_ARROW),
    ("+=", PLUSEQ),
    ("-=", MINUSEQ),
    ("*=", MULTEQ),
    ("/=", DIVEQ),
    ("%=", PERCEQ),
    ("(", LPAR),
    (")", RPAR),
    ("{", LBRACE),
    ("}", RBRACE),
    ("[", LBRACKET),
    ("]", RBRACKET),
    (".", DOT),
    (",", COMMA),
    (":", COLON),
    (";", SEMICOLON),
    ("=", EQ),
    ("+", PLUS),
    ("-", MINUS),
    ("*", MUL),
    ("/", DIV),
    ("%", PERC),
    ("!", EXCL),
    ("<", LT),
    (">", GT),
    ("?", QUEST),
    ("@", AT),
    ("&", AND),
    ("|", OR),
];
fn keyword(w: &str) -> K {
    match w {
        "abstract" => ABSTRACT_KEYWORD,
        "actual" => ACTUAL_KEYWORD,
        "all" => ALL_KEYWORD,
        "annotation" => ANNOTATION_KEYWORD,
        "as" => AS_KEYWORD,
        "break" => BREAK_KEYWORD,
        "by" => BY_KEYWORD,
        "catch" => CATCH_KEYWORD,
        "class" => CLASS_KEYWORD,
        "companion" => COMPANION_KEYWORD,
        "constructor" => CONSTRUCTOR_KEYWORD,
        "const" => CONST_KEYWORD,
        "context" => CONTEXT_KEYWORD,
        "continue" => CONTINUE_KEYWORD,
        "contract" => CONTRACT_KEYWORD,
        "crossinline" => CROSSINLINE_KEYWORD,
        "data" => DATA_KEYWORD,
        "delegate" => DELEGATE_KEYWORD,
        "do" => DO_KEYWORD,
        "dynamic" => DYNAMIC_KEYWORD,
        "else" => ELSE_KEYWORD,
        "enum" => ENUM_KEYWORD,
        "error" => ERROR_KEYWORD,
        "expect" => EXPECT_KEYWORD,
        "external" => EXTERNAL_KEYWORD,
        "false" => FALSE_KEYWORD,
        "field" => FIELD_KEYWORD,
        "file" => FILE_KEYWORD,
        "finally" => FINALLY_KEYWORD,
        "final" => FINAL_KEYWORD,
        "for" => FOR_KEYWORD,
        "fun" => FUN_KEYWORD,
        "get" => GET_KEYWORD,
        "if" => IF_KEYWORD,
        "import" => IMPORT_KEYWORD,
        "infix" => INFIX_KEYWORD,
        "init" => INIT_KEYWORD,
        "inline" => INLINE_KEYWORD,
        "inner" => INNER_KEYWORD,
        "interface" => INTERFACE_KEYWORD,
        "internal" => INTERNAL_KEYWORD,
        "in" => IN_KEYWORD,
        "is" => IS_KEYWORD,
        "lateinit" => LATEINIT_KEYWORD,
        "noinline" => NOINLINE_KEYWORD,
        "null" => NULL_KEYWORD,
        "object" => OBJECT_KEYWORD,
        "open" => OPEN_KEYWORD,
        "operator" => OPERATOR_KEYWORD,
        "out" => OUT_KEYWORD,
        "override" => OVERRIDE_KEYWORD,
        "package" => PACKAGE_KEYWORD,
        "param" => PARAM_KEYWORD,
        "private" => PRIVATE_KEYWORD,
        "property" => PROPERTY_KEYWORD,
        "protected" => PROTECTED_KEYWORD,
        "public" => PUBLIC_KEYWORD,
        "receiver" => RECEIVER_KEYWORD,
        "reified" => REIFIED_KEYWORD,
        "return" => RETURN_KEYWORD,
        "sealed" => SEALED_KEYWORD,
        "setparam" => SETPARAM_KEYWORD,
        "set" => SET_KEYWORD,
        "super" => SUPER_KEYWORD,
        "suspend" => SUSPEND_KEYWORD,
        "tailrec" => TAILREC_KEYWORD,
        "this" => THIS_KEYWORD,
        "throw" => THROW_KEYWORD,
        "true" => TRUE_KEYWORD,
        "try" => TRY_KEYWORD,
        "typeof" => TYPEOF_KEYWORD,
        "typealias" => TYPE_ALIAS_KEYWORD,
        "value" => VALUE_KEYWORD,
        "val" => VAL_KEYWORD,
        "vararg" => VARARG_KEYWORD,
        "var" => VAR_KEYWORD,
        "when" => WHEN_KEYWORD,
        "where" => WHERE_KEYWORD,
        "while" => WHILE_KEYWORD,
        _ => IDENTIFIER,
    }
}
