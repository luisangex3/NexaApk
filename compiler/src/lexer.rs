#[derive(Debug, Clone, PartialEq)]
pub enum TokenKind {
    Identifier(String),
    Number(i64),
    String(String),
    Print,
    Equal,
    Plus,
    LeftParen,
    RightParen,
    Newline,
    Eof,
}

#[derive(Debug, Clone)]
pub struct Token {
    pub kind: TokenKind,
    pub line: usize,
    pub column: usize,
}

pub fn lex(source: &str) -> Result<Vec<Token>, String> {
    let chars: Vec<char> = source.chars().collect();
    let mut tokens = Vec::new();
    let (mut i, mut line, mut column) = (0, 1, 1);

    while i < chars.len() {
        let c = chars[i];
        if c == ' ' || c == '\t' || c == '\r' {
            i += 1;
            column += 1;
            continue;
        }
        if c == '\n' || c == ';' {
            tokens.push(Token { kind: TokenKind::Newline, line, column });
            i += 1;
            if c == '\n' { line += 1; column = 1; } else { column += 1; }
            continue;
        }
        if c == '#' {
            while i < chars.len() && chars[i] != '\n' { i += 1; column += 1; }
            continue;
        }
        let start = column;
        if c.is_ascii_alphabetic() || c == '_' {
            let begin = i;
            while i < chars.len() && (chars[i].is_ascii_alphanumeric() || chars[i] == '_') {
                i += 1; column += 1;
            }
            let word: String = chars[begin..i].iter().collect();
            let kind = if word == "print" { TokenKind::Print } else { TokenKind::Identifier(word) };
            tokens.push(Token { kind, line, column: start });
            continue;
        }
        if c.is_ascii_digit() {
            let begin = i;
            while i < chars.len() && chars[i].is_ascii_digit() { i += 1; column += 1; }
            let text: String = chars[begin..i].iter().collect();
            let value = text.parse::<i64>().map_err(|_| format!("line {line}, column {start}: integer is out of range"))?;
            tokens.push(Token { kind: TokenKind::Number(value), line, column: start });
            continue;
        }
        if c == '"' {
            i += 1; column += 1;
            let mut value = String::new();
            let mut closed = false;
            while i < chars.len() {
                match chars[i] {
                    '"' => { i += 1; column += 1; closed = true; break; }
                    '\\' => {
                        i += 1; column += 1;
                        if i >= chars.len() { break; }
                        let escaped = match chars[i] {
                            'n' => '\n', 't' => '\t', '"' => '"', '\\' => '\\',
                            other => return Err(format!("line {line}, column {column}: unsupported escape \\{other}")),
                        };
                        value.push(escaped); i += 1; column += 1;
                    }
                    '\n' => return Err(format!("line {line}, column {start}: unterminated string")),
                    ch => { value.push(ch); i += 1; column += 1; }
                }
            }
            if !closed { return Err(format!("line {line}, column {start}: unterminated string")); }
            tokens.push(Token { kind: TokenKind::String(value), line, column: start });
            continue;
        }
        let kind = match c {
            '=' => TokenKind::Equal,
            '+' => TokenKind::Plus,
            '(' => TokenKind::LeftParen,
            ')' => TokenKind::RightParen,
            _ => return Err(format!("line {line}, column {column}: unexpected character '{c}'")),
        };
        tokens.push(Token { kind, line, column });
        i += 1; column += 1;
    }
    tokens.push(Token { kind: TokenKind::Eof, line, column });
    Ok(tokens)
}
