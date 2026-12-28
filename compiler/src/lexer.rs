#[derive(Debug, Clone, PartialEq)]
pub enum TokenKind {
    Identifier(String),
    Number(i64),
    Decimal(f64),
    String(String),
    Print, Fn, Return, If, Else, While, For, In, Break, Continue, Try, Catch, Throw, Finally, True, False, Null, Let, Const, Import, As, From, Public, Private,
    FatArrow,
    Plus, Minus, Star, Slash, Percent,
    Equal, EqualEqual, Bang, BangEqual, Less, LessEqual, Greater, GreaterEqual, Arrow,
    AndAnd, OrOr,
    LeftParen, RightParen, LeftBrace, RightBrace, LeftBracket, RightBracket, Colon, Comma, Dot,
    Newline, Eof,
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
        if c == '#' || (c == '/' && chars.get(i + 1) == Some(&'/')) {
            while i < chars.len() && chars[i] != '\n' { i += 1; column += 1; }
            continue;
        }

        let start = column;
        if c.is_ascii_alphabetic() || c == '_' {
            let begin = i;
            while i < chars.len() && (chars[i].is_ascii_alphanumeric() || chars[i] == '_') {
                i += 1;
                column += 1;
            }
            let word: String = chars[begin..i].iter().collect();
            let kind = match word.as_str() {
                "print" | "say" | "show" | "mostrar" | "imprimir" => TokenKind::Print,
                "fn" | "function" | "func" | "funcion" => TokenKind::Fn,
                "return" | "retornar" => TokenKind::Return,
                "if" | "si" => TokenKind::If,
                "else" | "sino" => TokenKind::Else,
                "while" | "mientras" => TokenKind::While,
                "for" | "para" => TokenKind::For,
                "in" | "en" => TokenKind::In,
                "break" | "romper" => TokenKind::Break,
                "continue" | "continuar" => TokenKind::Continue,
                "try" | "intentar" => TokenKind::Try,
                "catch" | "capturar" => TokenKind::Catch,
                "throw" | "lanzar" => TokenKind::Throw,
                "finally" | "finalmente" => TokenKind::Finally,
                "true" | "verdadero" => TokenKind::True,
                "false" | "falso" => TokenKind::False,
                "null" | "nulo" => TokenKind::Null,
                "let" | "var" | "dato" => TokenKind::Let,
                "const" | "constante" | "fijo" => TokenKind::Const,
                "import" | "importar" => TokenKind::Import,
                "as" | "como" => TokenKind::As,
                "from" | "desde" => TokenKind::From,
                "public" | "publico" => TokenKind::Public,
                "private" | "privado" => TokenKind::Private,
                "y" => TokenKind::AndAnd,
                "o" => TokenKind::OrOr,
                "no" => TokenKind::Bang,
                _ => TokenKind::Identifier(word),
            };
            tokens.push(Token { kind, line, column: start });
            continue;
        }

        if c.is_ascii_digit() {
            let begin = i;
            while i < chars.len() && chars[i].is_ascii_digit() {
                i += 1;
                column += 1;
            }

            // A dot is part of a decimal only when at least one digit follows it.
            let is_decimal = chars.get(i) == Some(&'.')
                && chars.get(i + 1).map(|next| next.is_ascii_digit()).unwrap_or(false);
            if is_decimal {
                i += 1;
                column += 1;
                while i < chars.len() && chars[i].is_ascii_digit() {
                    i += 1;
                    column += 1;
                }
            }

            let text: String = chars[begin..i].iter().collect();
            let kind = if is_decimal {
                let value = text.parse::<f64>()
                    .map_err(|_| format!("line {line}, column {start}: decimal is out of range"))?;
                if !value.is_finite() {
                    return Err(format!("line {line}, column {start}: decimal must be finite"));
                }
                TokenKind::Decimal(value)
            } else {
                let value = text.parse::<i64>()
                    .map_err(|_| format!("line {line}, column {start}: integer is out of range"))?;
                TokenKind::Number(value)
            };
            tokens.push(Token { kind, line, column: start });
            continue;
        }

        if c == '"' {
            i += 1;
            column += 1;
            let mut value = String::new();
            let mut closed = false;
            while i < chars.len() {
                match chars[i] {
                    '"' => { i += 1; column += 1; closed = true; break; }
                    '\\' => {
                        i += 1;
                        column += 1;
                        if i >= chars.len() { break; }
                        let escaped = match chars[i] {
                            'n' => '\n',
                            't' => '\t',
                            '"' => '"',
                            '\\' => '\\',
                            other => return Err(format!("line {line}, column {column}: unsupported escape \\{other}")),
                        };
                        value.push(escaped);
                        i += 1;
                        column += 1;
                    }
                    '\n' => return Err(format!("line {line}, column {start}: unterminated string")),
                    ch => { value.push(ch); i += 1; column += 1; }
                }
            }
            if !closed {
                return Err(format!("line {line}, column {start}: unterminated string"));
            }
            tokens.push(Token { kind: TokenKind::String(value), line, column: start });
            continue;
        }

        let next = chars.get(i + 1).copied();
        let (kind, width) = match (c, next) {
            ('=', Some('>')) => (TokenKind::FatArrow, 2),
            ('-', Some('>')) => (TokenKind::Arrow, 2),
            ('=', Some('=')) => (TokenKind::EqualEqual, 2),
            ('!', Some('=')) => (TokenKind::BangEqual, 2),
            ('<', Some('=')) => (TokenKind::LessEqual, 2),
            ('>', Some('=')) => (TokenKind::GreaterEqual, 2),
            ('&', Some('&')) => (TokenKind::AndAnd, 2),
            ('|', Some('|')) => (TokenKind::OrOr, 2),
            ('=', _) => (TokenKind::Equal, 1),
            ('!', _) => (TokenKind::Bang, 1),
            ('<', _) => (TokenKind::Less, 1),
            ('>', _) => (TokenKind::Greater, 1),
            ('+', _) => (TokenKind::Plus, 1),
            ('-', _) => (TokenKind::Minus, 1),
            ('*', _) => (TokenKind::Star, 1),
            ('/', _) => (TokenKind::Slash, 1),
            ('%', _) => (TokenKind::Percent, 1),
            ('(', _) => (TokenKind::LeftParen, 1),
            (')', _) => (TokenKind::RightParen, 1),
            ('{', _) => (TokenKind::LeftBrace, 1),
            ('}', _) => (TokenKind::RightBrace, 1),
            ('[', _) => (TokenKind::LeftBracket, 1),
            (']', _) => (TokenKind::RightBracket, 1),
            (':', _) => (TokenKind::Colon, 1),
            (',', _) => (TokenKind::Comma, 1),
            ('.', _) => (TokenKind::Dot, 1),
            _ => return Err(format!("line {line}, column {column}: unexpected character '{c}'")),
        };
        tokens.push(Token { kind, line, column });
        i += width;
        column += width;
    }

    tokens.push(Token { kind: TokenKind::Eof, line, column });
    Ok(tokens)
}
