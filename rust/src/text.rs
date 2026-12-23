pub fn ws_char(c: char) -> bool {
    (c.is_whitespace() && c != '\u{85}') || ('\u{1c}'..='\u{1f}').contains(&c)
}

pub fn has_nl(s: &str) -> bool {
    s.as_bytes().contains(&b'\n')
}

pub fn unquote(s: &str) -> &str {
    if s.len() >= 2 && s.starts_with('`') && s.ends_with('`') {
        &s[1..s.len() - 1]
    } else {
        s
    }
}

pub fn collapse(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    let mut ws = false;
    for c in s.chars() {
        if matches!(c, ' ' | '\t'..='\r') {
            if !ws {
                out.push(' ')
            }
            ws = true
        } else {
            out.push(c);
            ws = false
        }
    }
    out
}

pub fn width(s: &str) -> i32 {
    if s.is_ascii() {
        s.len() as i32
    } else {
        s.chars().map(|c| c.len_utf16() as i32).sum()
    }
}
