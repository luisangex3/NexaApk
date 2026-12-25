use crate::lexer::{Token, TokenKind};

#[derive(Debug, Clone)]
pub enum Expr {
    Number(i64),
    String(String),
    Variable(String),
    Add(Box<Expr>, Box<Expr>),
}

#[derive(Debug, Clone)]
pub enum Statement {
    Assign(String, Expr),
    Print(Expr),
}

pub type Program = Vec<Statement>;

pub fn parse(tokens: Vec<Token>) -> Result<Program, String> {
    let mut parser = Parser { tokens, current: 0 };
    parser.program()
}

struct Parser {
    tokens: Vec<Token>,
    current: usize,
}

impl Parser {
    fn program(&mut self) -> Result<Program, String> {
        let mut statements = Vec::new();
        self.skip_newlines();
        while !matches!(self.peek(), TokenKind::Eof) {
            statements.push(self.statement()?);
            if !matches!(self.peek(), TokenKind::Newline | TokenKind::Eof) {
                return self.error("expected a new line after statement");
            }
            self.skip_newlines();
        }
        Ok(statements)
    }

    fn statement(&mut self) -> Result<Statement, String> {
        if matches!(self.peek(), TokenKind::Print) {
            self.advance();
            self.consume(TokenKind::LeftParen, "expected '(' after print")?;
            let value = self.expression()?;
            self.consume(TokenKind::RightParen, "expected ')' after print value")?;
            return Ok(Statement::Print(value));
        }
        if let TokenKind::Identifier(name) = self.peek().clone() {
            self.advance();
            self.consume(TokenKind::Equal, "expected '=' after variable name")?;
            let value = self.expression()?;
            return Ok(Statement::Assign(name, value));
        }
        self.error("expected an assignment or print(...)")
    }

    fn expression(&mut self) -> Result<Expr, String> {
        let mut expr = self.primary()?;
        while matches!(self.peek(), TokenKind::Plus) {
            self.advance();
            let right = self.primary()?;
            expr = Expr::Add(Box::new(expr), Box::new(right));
        }
        Ok(expr)
    }

    fn primary(&mut self) -> Result<Expr, String> {
        match self.advance().kind.clone() {
            TokenKind::Number(value) => Ok(Expr::Number(value)),
            TokenKind::String(value) => Ok(Expr::String(value)),
            TokenKind::Identifier(name) => Ok(Expr::Variable(name)),
            _ => self.error("expected a number, string or variable"),
        }
    }

    fn consume(&mut self, expected: TokenKind, message: &str) -> Result<(), String> {
        if std::mem::discriminant(self.peek()) == std::mem::discriminant(&expected) {
            self.advance();
            Ok(())
        } else { self.error(message) }
    }

    fn skip_newlines(&mut self) {
        while matches!(self.peek(), TokenKind::Newline) { self.advance(); }
    }

    fn peek(&self) -> &TokenKind { &self.tokens[self.current].kind }

    fn advance(&mut self) -> &Token {
        let index = self.current;
        if !matches!(self.tokens[index].kind, TokenKind::Eof) { self.current += 1; }
        &self.tokens[index]
    }

    fn error<T>(&self, message: &str) -> Result<T, String> {
        let token = &self.tokens[self.current];
        Err(format!("line {}, column {}: {message}", token.line, token.column))
    }
}
