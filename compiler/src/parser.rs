use crate::lexer::{Token, TokenKind};

#[derive(Debug, Clone, PartialEq)]
pub enum TypeName {
    Number,
    String,
    Boolean,
    Null,
    Array(Box<TypeName>),
    Map(Box<TypeName>),
    Any,
}

#[derive(Debug, Clone)]
pub struct Parameter {
    pub name: String,
    pub annotation: Option<TypeName>,
}

#[derive(Debug, Clone)]
pub enum UnaryOp { Negate, Not }

#[derive(Debug, Clone)]
pub enum BinaryOp {
    Add, Subtract, Multiply, Divide, Remainder,
    Equal, NotEqual, Less, LessEqual, Greater, GreaterEqual,
    And, Or,
}

#[derive(Debug, Clone)]
pub enum Expr {
    Number(i64),
    Decimal(f64),
    String(String),
    Bool(bool),
    Null,
    Variable(String),
    Array(Vec<Expr>),
    Map(Vec<(Expr, Expr)>),
    Index(Box<Expr>, Box<Expr>),
    Unary(UnaryOp, Box<Expr>),
    Binary(Box<Expr>, BinaryOp, Box<Expr>),
    Call(String, Vec<Expr>),
    Invoke(Box<Expr>, Vec<Expr>),
    Lambda(Vec<Parameter>, Box<Expr>),
}

#[derive(Debug, Clone)]
pub struct Function {
    pub name: String,
    pub params: Vec<Parameter>,
    pub return_type: Option<TypeName>,
    pub body: Vec<Statement>,
    /// Existing functions stay public by default for backwards compatibility.
    pub is_public: bool,
}

#[derive(Debug, Clone)]
pub enum Statement {
    Assign {
        name: String,
        value: Expr,
        constant: bool,
        annotation: Option<TypeName>,
    },
    IndexAssign { name: String, index: Expr, value: Expr },
    Import(String),
    ImportAs { path: String, alias: String },
    ImportNames { path: String, names: Vec<String> },
    Print(Expr),
    Function(Function),
    Return(Expr),
    Throw(Expr),
    Break,
    Continue,
    TryCatch { body: Vec<Statement>, error_name: String, catch_body: Vec<Statement>, finally_body: Option<Vec<Statement>> },
    If { condition: Expr, then_body: Vec<Statement>, else_body: Vec<Statement> },
    While { condition: Expr, body: Vec<Statement> },
    For { name: String, end: Expr, body: Vec<Statement> },
    Expression(Expr),
}

pub type Program = Vec<Statement>;

pub fn parse(tokens: Vec<Token>) -> Result<Program, String> {
    Parser { tokens, current: 0 }.program()
}

struct Parser {
    tokens: Vec<Token>,
    current: usize,
}

impl Parser {
    fn program(&mut self) -> Result<Program, String> {
        let mut statements = Vec::new();
        self.skip_newlines();
        while !self.is_at_end() {
            statements.push(self.statement()?);
            if !self.check(&TokenKind::Newline) && !self.check(&TokenKind::RightBrace) && !self.is_at_end() {
                return self.error("expected a new line after statement");
            }
            self.skip_newlines();
        }
        Ok(statements)
    }

    fn statement(&mut self) -> Result<Statement, String> {
        if self.matches(&TokenKind::Import) {
            if self.matches(&TokenKind::LeftBrace) {
                let mut names = Vec::new();
                self.skip_newlines();
                if !self.check(&TokenKind::RightBrace) {
                    loop {
                        let name = self.identifier("expected a function name inside selective import")?;
                        let alias = if self.matches(&TokenKind::As) {
                            Some(self.identifier("expected a local function name after 'as'")?)
                        } else {
                            None
                        };
                        let local_name = alias.as_deref().unwrap_or(&name);
                        if names.iter().any(|entry: &String| {
                            entry.split_once(" as ").map(|(_, local)| local).unwrap_or(entry) == local_name
                        }) {
                            return self.error("a local function name can only appear once in a selective import");
                        }
                        names.push(match alias {
                            Some(alias) => format!("{name} as {alias}"),
                            None => name,
                        });
                        self.skip_newlines();
                        if !self.matches(&TokenKind::Comma) { break; }
                        self.skip_newlines();
                    }
                }
                self.consume(&TokenKind::RightBrace, "expected '}' after selective import names")?;
                self.consume(&TokenKind::From, "expected 'from' (or 'desde') after selective import names")?;
                let path = match self.advance().kind.clone() {
                    TokenKind::String(path) => {
                        if path.trim().is_empty() { return self.error("import path cannot be empty"); }
                        path
                    }
                    _ => return self.error("expected a quoted module path after 'from'"),
                };
                if names.is_empty() {
                    return self.error("selective import must name at least one function");
                }
                return Ok(Statement::ImportNames { path, names });
            }

            let path = match self.advance().kind.clone() {
                TokenKind::String(path) => {
                    if path.trim().is_empty() { return self.error("import path cannot be empty"); }
                    path
                }
                _ => return self.error("expected a quoted file path after import"),
            };
            if self.matches(&TokenKind::As) {
                let alias = self.identifier("expected a module alias after 'as'")?;
                return Ok(Statement::ImportAs { path, alias });
            }
            return Ok(Statement::Import(path));
        }
        if self.matches(&TokenKind::Print) {
            // Parentheses remain supported, but simple output can be written
            // as: mostrar "Hola" or say name.
            let value = if self.matches(&TokenKind::LeftParen) {
                let value = self.expression()?;
                self.consume(&TokenKind::RightParen, "expected ')' after output value")?;
                value
            } else {
                self.expression()?
            };
            return Ok(Statement::Print(value));
        }
        if self.matches(&TokenKind::Public) {
            self.consume(&TokenKind::Fn, "expected 'fn' after public")?;
            return self.function(true);
        }
        if self.matches(&TokenKind::Private) {
            self.consume(&TokenKind::Fn, "expected 'fn' after private")?;
            return self.function(false);
        }
        if self.matches(&TokenKind::Fn) { return self.function(true); }
        if self.matches(&TokenKind::Return) {
            let value = if self.check(&TokenKind::Newline) || self.check(&TokenKind::RightBrace) || self.is_at_end() {
                Expr::Null
            } else {
                self.expression()?
            };
            return Ok(Statement::Return(value));
        }
        if self.matches(&TokenKind::Throw) {
            if self.check(&TokenKind::Newline) || self.check(&TokenKind::RightBrace) || self.is_at_end() {
                return self.error("expected a value after throw");
            }
            return Ok(Statement::Throw(self.expression()?));
        }
        if self.matches(&TokenKind::Break) { return Ok(Statement::Break); }
        if self.matches(&TokenKind::Continue) { return Ok(Statement::Continue); }
        if self.matches(&TokenKind::Try) { return self.try_statement(); }
        if self.matches(&TokenKind::If) { return self.if_statement(); }
        if self.matches(&TokenKind::While) { return self.while_statement(); }
        if self.matches(&TokenKind::For) { return self.for_statement(); }
        if self.matches(&TokenKind::Let) {
            return self.variable_declaration(false);
        }
        if self.matches(&TokenKind::Const) {
            return self.variable_declaration(true);
        }

        if let TokenKind::Identifier(name) = self.peek().kind.clone() {
            if self.check_next(&TokenKind::Equal) {
                self.advance();
                self.advance();
                return Ok(Statement::Assign {
                    name,
                    value: self.expression()?,
                    constant: false,
                    annotation: None,
                });
            }
            if self.check_next(&TokenKind::Colon) {
                self.advance();
                self.advance();
                let annotation = self.type_annotation()?;
                self.consume(&TokenKind::Equal, "expected '=' after variable type annotation")?;
                return Ok(Statement::Assign {
                    name,
                    value: self.expression()?,
                    constant: false,
                    annotation: Some(annotation),
                });
            }
            if self.check_next(&TokenKind::LeftBracket) {
                let target = self.expression()?;
                if self.matches(&TokenKind::Equal) {
                    let (name, index) = match target {
                        Expr::Index(collection, index) => match *collection {
                            Expr::Variable(name) => (name, *index),
                            _ => return self.error("indexed assignment requires a named array or map"),
                        },
                        _ => return self.error("invalid indexed assignment target"),
                    };
                    return Ok(Statement::IndexAssign { name, index, value: self.expression()? });
                }
                return Ok(Statement::Expression(target));
            }
        }
        Ok(Statement::Expression(self.expression()?))
    }

    fn variable_declaration(&mut self, constant: bool) -> Result<Statement, String> {
        let name = self.identifier("expected a variable name after declaration keyword")?;
        let annotation = if self.matches(&TokenKind::Colon) {
            Some(self.type_annotation()?)
        } else {
            None
        };
        self.consume(&TokenKind::Equal, "expected '=' after variable declaration")?;
        Ok(Statement::Assign { name, value: self.expression()?, constant, annotation })
    }

    fn type_annotation(&mut self) -> Result<TypeName, String> {
        let raw = self.identifier("expected a type name")?;
        let name = raw.to_ascii_lowercase();
        match name.as_str() {
            "number" | "int" | "integer" => Ok(TypeName::Number),
            "string" | "str" => Ok(TypeName::String),
            "boolean" | "bool" => Ok(TypeName::Boolean),
            "null" | "void" => Ok(TypeName::Null),
            "any" => Ok(TypeName::Any),
            "array" | "list" => {
                let inner = if self.matches(&TokenKind::Less) {
                    let item_type = self.type_annotation()?;
                    self.consume(&TokenKind::Greater, "expected '>' after array item type")?;
                    item_type
                } else {
                    TypeName::Any
                };
                Ok(TypeName::Array(Box::new(inner)))
            }
            "map" | "object" => {
                let value_type = if self.matches(&TokenKind::Less) {
                    let key_type = self.type_annotation()?;
                    if key_type != TypeName::String {
                        return self.error("map key type must be string");
                    }
                    self.consume(&TokenKind::Comma, "expected ',' between map key and value types")?;
                    let value_type = self.type_annotation()?;
                    self.consume(&TokenKind::Greater, "expected '>' after map value type")?;
                    value_type
                } else {
                    TypeName::Any
                };
                Ok(TypeName::Map(Box::new(value_type)))
            }
            _ => self.error(&format!("unknown type '{raw}'")),
        }
    }

    fn function(&mut self, is_public: bool) -> Result<Statement, String> {
        let name = self.identifier("expected a function name after fn")?;
        self.consume(&TokenKind::LeftParen, "expected '(' after function name")?;
        let mut params = Vec::new();
        if !self.check(&TokenKind::RightParen) {
            loop {
                let param_name = self.identifier("expected a parameter name")?;
                if params.iter().any(|param: &Parameter| param.name == param_name) {
                    return self.error("duplicate parameter name");
                }
                let annotation = if self.matches(&TokenKind::Colon) {
                    Some(self.type_annotation()?)
                } else {
                    None
                };
                params.push(Parameter { name: param_name, annotation });
                if !self.matches(&TokenKind::Comma) { break; }
                self.skip_newlines();
            }
        }
        self.consume(&TokenKind::RightParen, "expected ')' after parameters")?;
        let return_type = if self.matches(&TokenKind::Arrow) {
            Some(self.type_annotation()?)
        } else {
            None
        };
        let body = self.block()?;
        Ok(Statement::Function(Function { name, params, return_type, body, is_public }))
    }

    fn try_statement(&mut self) -> Result<Statement, String> {
        let body = self.block()?;
        self.skip_newlines();
        self.consume(&TokenKind::Catch, "expected 'catch' after try block")?;
        let error_name = match self.advance().kind.clone() {
            TokenKind::Identifier(name) => name,
            _ => return self.error("expected an error variable name after catch"),
        };
        let catch_body = self.block()?;
        let after_catch = self.current;
        self.skip_newlines();
        let finally_body = if self.matches(&TokenKind::Finally) {
            Some(self.block()?)
        } else {
            self.current = after_catch;
            None
        };
        Ok(Statement::TryCatch { body, error_name, catch_body, finally_body })
    }

    fn if_statement(&mut self) -> Result<Statement, String> {
        let condition = self.expression()?;
        let then_body = self.block()?;
        // Look ahead for an `else` without consuming the newline that separates
        // this `if` from the next statement when no `else` is present.
        let after_then = self.current;
        self.skip_newlines();
        let else_body = if self.matches(&TokenKind::Else) {
            self.block()?
        } else {
            self.current = after_then;
            Vec::new()
        };
        Ok(Statement::If { condition, then_body, else_body })
    }

    fn while_statement(&mut self) -> Result<Statement, String> {
        let condition = self.expression()?;
        let body = self.block()?;
        Ok(Statement::While { condition, body })
    }

    fn for_statement(&mut self) -> Result<Statement, String> {
        let name = self.identifier("expected a loop variable after for")?;
        self.consume(&TokenKind::In, "expected 'in' after loop variable")?;
        let end = self.expression()?;
        let body = self.block()?;
        Ok(Statement::For { name, end, body })
    }

    fn block(&mut self) -> Result<Vec<Statement>, String> {
        self.consume(&TokenKind::LeftBrace, "expected '{' to begin block")?;
        let mut statements = Vec::new();
        self.skip_newlines();
        while !self.check(&TokenKind::RightBrace) && !self.is_at_end() {
            statements.push(self.statement()?);
            if !self.check(&TokenKind::Newline) && !self.check(&TokenKind::RightBrace) {
                return self.error("expected a new line between block statements");
            }
            self.skip_newlines();
        }
        self.consume(&TokenKind::RightBrace, "expected '}' to close block")?;
        Ok(statements)
    }

    fn expression(&mut self) -> Result<Expr, String> { self.binary(1) }

    fn binary(&mut self, min_precedence: u8) -> Result<Expr, String> {
        let mut left = self.unary()?;
        loop {
            let (op, precedence) = match &self.peek().kind {
                TokenKind::OrOr => (BinaryOp::Or, 1),
                TokenKind::AndAnd => (BinaryOp::And, 2),
                TokenKind::EqualEqual => (BinaryOp::Equal, 3),
                TokenKind::BangEqual => (BinaryOp::NotEqual, 3),
                TokenKind::Less => (BinaryOp::Less, 4),
                TokenKind::LessEqual => (BinaryOp::LessEqual, 4),
                TokenKind::Greater => (BinaryOp::Greater, 4),
                TokenKind::GreaterEqual => (BinaryOp::GreaterEqual, 4),
                TokenKind::Plus => (BinaryOp::Add, 5),
                TokenKind::Minus => (BinaryOp::Subtract, 5),
                TokenKind::Star => (BinaryOp::Multiply, 6),
                TokenKind::Slash => (BinaryOp::Divide, 6),
                TokenKind::Percent => (BinaryOp::Remainder, 6),
                _ => break,
            };
            if precedence < min_precedence { break; }
            self.advance();
            let right = self.binary(precedence + 1)?;
            left = Expr::Binary(Box::new(left), op, Box::new(right));
        }
        Ok(left)
    }

    fn unary(&mut self) -> Result<Expr, String> {
        if self.matches(&TokenKind::Bang) {
            return Ok(Expr::Unary(UnaryOp::Not, Box::new(self.unary()?)));
        }
        if self.matches(&TokenKind::Minus) {
            return Ok(Expr::Unary(UnaryOp::Negate, Box::new(self.unary()?)));
        }
        self.primary()
    }

    fn array_literal(&mut self) -> Result<Expr, String> {
        let mut values = Vec::new();
        self.skip_newlines();
        if !self.check(&TokenKind::RightBracket) {
            loop {
                values.push(self.expression()?);
                self.skip_newlines();
                if !self.matches(&TokenKind::Comma) { break; }
                self.skip_newlines();
                if self.check(&TokenKind::RightBracket) { break; }
            }
        }
        self.consume(&TokenKind::RightBracket, "expected ']' after array elements")?;
        Ok(Expr::Array(values))
    }

    fn map_literal(&mut self) -> Result<Expr, String> {
        let mut entries = Vec::new();
        self.skip_newlines();
        if !self.check(&TokenKind::RightBrace) {
            loop {
                let key = self.expression()?;
                self.consume(&TokenKind::Colon, "expected ':' between map key and value")?;
                let value = self.expression()?;
                entries.push((key, value));
                self.skip_newlines();
                if !self.matches(&TokenKind::Comma) { break; }
                self.skip_newlines();
                if self.check(&TokenKind::RightBrace) { break; }
            }
        }
        self.consume(&TokenKind::RightBrace, "expected '}' after map entries")?;
        Ok(Expr::Map(entries))
    }

    fn lambda_expression(&mut self) -> Result<Expr, String> {
        self.consume(&TokenKind::LeftParen, "expected '(' after fn in anonymous function")?;
        let mut params = Vec::new();
        if !self.check(&TokenKind::RightParen) {
            loop {
                let name = self.identifier("expected a parameter name in anonymous function")?;
                if params.iter().any(|param: &Parameter| param.name == name) {
                    return self.error("duplicate anonymous function parameter");
                }
                let annotation = if self.matches(&TokenKind::Colon) {
                    Some(self.type_annotation()?)
                } else {
                    None
                };
                params.push(Parameter { name, annotation });
                if !self.matches(&TokenKind::Comma) { break; }
                self.skip_newlines();
            }
        }
        self.consume(&TokenKind::RightParen, "expected ')' after anonymous function parameters")?;
        self.consume(&TokenKind::FatArrow, "expected '=>' after anonymous function parameters")?;
        let body = self.expression()?;
        Ok(Expr::Lambda(params, Box::new(body)))
    }

    fn arguments(&mut self) -> Result<Vec<Expr>, String> {
        let mut args = Vec::new();
        self.skip_newlines();
        if !self.check(&TokenKind::RightParen) {
            loop {
                args.push(self.expression()?);
                self.skip_newlines();
                if !self.matches(&TokenKind::Comma) { break; }
                self.skip_newlines();
            }
        }
        self.consume(&TokenKind::RightParen, "expected ')' after function arguments")?;
        Ok(args)
    }

    fn primary(&mut self) -> Result<Expr, String> {
        self.skip_newlines();
        let token = self.advance().clone();
        let mut expr = match token.kind {
            TokenKind::Number(value) => Expr::Number(value),
            TokenKind::Decimal(value) => Expr::Decimal(value),
            TokenKind::String(value) => Expr::String(value),
            TokenKind::True => Expr::Bool(true),
            TokenKind::False => Expr::Bool(false),
            TokenKind::Null => Expr::Null,
            TokenKind::Identifier(name) => Expr::Variable(name),
            TokenKind::Fn => self.lambda_expression()?,
            TokenKind::LeftParen => {
                self.skip_newlines();
                let value = self.expression()?;
                self.skip_newlines();
                self.consume(&TokenKind::RightParen, "expected ')' after expression")?;
                value
            }
            TokenKind::LeftBracket => self.array_literal()?,
            TokenKind::LeftBrace => self.map_literal()?,
            _ => return Err(format!("line {}, column {}: expected an expression", token.line, token.column)),
        };

        loop {
            if self.matches(&TokenKind::Dot) {
                let member = self.identifier("expected a name after '.'")?;
                match &mut expr {
                    Expr::Variable(name) => {
                        name.push('.');
                        name.push_str(&member);
                    }
                    _ => return self.error("module-qualified names must start with an identifier"),
                }
            } else if self.matches(&TokenKind::LeftParen) {
                let args = self.arguments()?;
                expr = match expr {
                    Expr::Variable(name) => Expr::Call(name, args),
                    other => Expr::Invoke(Box::new(other), args),
                };
            } else if self.matches(&TokenKind::LeftBracket) {
                let index = self.expression()?;
                self.consume(&TokenKind::RightBracket, "expected ']' after index")?;
                expr = Expr::Index(Box::new(expr), Box::new(index));
            } else {
                break;
            }
        }
        Ok(expr)
    }

    fn identifier(&mut self, message: &str) -> Result<String, String> {
        match self.advance().kind.clone() {
            TokenKind::Identifier(name) => Ok(name),
            _ => self.error(message),
        }
    }

    fn consume(&mut self, expected: &TokenKind, message: &str) -> Result<(), String> {
        if self.matches(expected) { Ok(()) } else { self.error(message) }
    }

    fn matches(&mut self, expected: &TokenKind) -> bool {
        if self.check(expected) { self.advance(); true } else { false }
    }

    fn check(&self, expected: &TokenKind) -> bool {
        std::mem::discriminant(&self.peek().kind) == std::mem::discriminant(expected)
    }

    fn check_next(&self, expected: &TokenKind) -> bool {
        let index = (self.current + 1).min(self.tokens.len() - 1);
        std::mem::discriminant(&self.tokens[index].kind) == std::mem::discriminant(expected)
    }

    fn skip_newlines(&mut self) { while self.matches(&TokenKind::Newline) {} }
    fn is_at_end(&self) -> bool { matches!(&self.peek().kind, TokenKind::Eof) }
    fn peek(&self) -> &Token { &self.tokens[self.current] }

    fn advance(&mut self) -> &Token {
        let index = self.current;
        if !self.is_at_end() { self.current += 1; }
        &self.tokens[index]
    }

    fn error<T>(&self, message: &str) -> Result<T, String> {
        let token = self.peek();
        Err(format!("line {}, column {}: {message}", token.line, token.column))
    }
}

#[cfg(test)]
mod friendly_syntax_tests {
    use super::{parse, Expr, Statement};
    use crate::lexer;

    #[test]
    fn parses_expression_lambdas_and_function_invocation() {
        let program = parse(lexer::lex(r#"
double = fn (value: number) => value * 2
result = double(21)
items = map([1, 2], fn (item) => item + 1)
"#).unwrap()).unwrap();
        assert!(matches!(
            &program[0],
            Statement::Assign { value: Expr::Lambda(params, body), .. }
                if params.len() == 1 && matches!(body.as_ref(), Expr::Binary(_, _, _))
        ));
        assert!(matches!(
            &program[1],
            Statement::Assign { value: Expr::Call(name, args), .. }
                if name == "double" && args.len() == 1
        ));
        assert!(matches!(
            &program[2],
            Statement::Assign { value: Expr::Call(name, args), .. }
                if name == "map" && matches!(args.get(1), Some(Expr::Lambda(_, _)))
        ));
    }

    #[test]
    fn parses_friendly_spanish_and_english_keywords() {
        let source = r#"
var nombre = "Ada"
funcion saludar(persona: string) {
    mostrar "Hola, " + persona
}
saludar(nombre)
imprimir("Bienvenida")
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();

        assert!(matches!(
            &program[0],
            Statement::Assign { name, .. } if name == "nombre"
        ));
        match &program[1] {
            Statement::Function(function) => {
                assert_eq!(function.name, "saludar");
                assert!(matches!(function.body.first(), Some(Statement::Print(_))));
            }
            _ => panic!("expected function declaration"),
        }
        assert!(matches!(
            &program[2],
            Statement::Expression(Expr::Call(name, _)) if name == "saludar"
        ));
        assert!(matches!(&program[3], Statement::Print(_)));
    }

    #[test]
    fn parses_throw_in_english_and_spanish_and_requires_a_value() {
        let source = r#"
throw "failure"
lanzar 42
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();
        assert_eq!(program.len(), 2);
        assert!(matches!(&program[0], Statement::Throw(_)));
        assert!(matches!(&program[1], Statement::Throw(_)));
        assert!(parse(lexer::lex("throw").unwrap()).unwrap_err().contains("value after throw"));
    }

    #[test]
    fn parses_try_catch_in_english_and_spanish() {
        let program = parse(lexer::lex(r#"
try {
    print(read_text("missing.txt"))
}
catch error {
    mostrar error
}
intentar {
    mostrar "inside"
}
capturar falla {
    mostrar "bad"
}
"#).unwrap()).unwrap();
        assert!(matches!(&program[0], Statement::TryCatch { error_name, .. } if error_name == "error"));
        assert!(matches!(&program[1], Statement::TryCatch { error_name, .. } if error_name == "falla"));
    }

    #[test]
    fn parses_finally_in_english_and_spanish() {
        let source = r#"
try {
    print("work")
} catch error {
    print(error)
}
finally {
    print("cleanup")
}
intentar {
    print("trabajo")
} capturar falla {
    print(falla)
} finalmente {
    print("limpieza")
}
print("after")
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();
        assert_eq!(program.len(), 3);
        assert!(matches!(
            &program[0],
            Statement::TryCatch { finally_body: Some(body), .. } if body.len() == 1
        ));
        assert!(matches!(
            &program[1],
            Statement::TryCatch { finally_body: Some(body), .. } if body.len() == 1
        ));
    }

    #[test]
    fn try_requires_a_catch_block_and_named_error() {
        assert!(parse(lexer::lex("try { print(1) }").unwrap()).unwrap_err().contains("expected 'catch'"));
        assert!(parse(lexer::lex("try { print(1) } catch { print(2) }").unwrap()).unwrap_err().contains("error variable name"));
    }
    #[test]
    fn preserves_newline_after_if_without_else() {
        let source = r#"
if true {
    print("inside")
}
print("after")
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();
        assert_eq!(program.len(), 2);
    }
    #[test]
    fn parses_all_arguments_in_calls_without_dropping_extras() {
        let program = parse(lexer::lex("print(range(1, 2, 3, 4))").unwrap()).unwrap();
        match &program[0] {
            Statement::Print(Expr::Call(name, arguments)) => {
                assert_eq!(name, "range");
                assert_eq!(arguments.len(), 4);
            }
            _ => panic!("expected print of function call"),
        }
    }
    #[test]
    fn parses_break_and_continue_keywords_in_both_languages() {
        let source = r#"
while true {
    if false {
        break
    }
    continuar
    romper
}
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();
        match &program[0] {
            Statement::While { body, .. } => {
                match &body[0] {
                    Statement::If { then_body, .. } => assert!(matches!(&then_body[0], Statement::Break)),
                    _ => panic!("expected if statement"),
                }
                assert!(matches!(&body[1], Statement::Continue));
                assert!(matches!(&body[2], Statement::Break));
            }
            _ => panic!("expected while statement"),
        }
    }
    #[test]
    fn preserves_original_parenthesized_print_and_fn_keywords() {
        let source = r#"
let name = "Ada"
fn greet(person: string) {
    print("Hello, " + person)
}
greet(name)
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();
        assert!(matches!(&program[1], Statement::Function(_)));
        match &program[1] {
            Statement::Function(function) => {
                assert!(matches!(function.body.first(), Some(Statement::Print(_))));
            }
            _ => unreachable!(),
        }
    }

    #[test]
    fn parses_spanish_control_flow_boolean_and_import_aliases() {
        let source = r#"
constante activo = verdadero
var cuenta = 0
mientras cuenta < 2 y activo {
    si no falso {
        mostrar cuenta
    } sino {
        imprimir "desactivado"
    }
    cuenta = cuenta + 1
}
para indice en 2 {
    mostrar indice
}
funcion doble(valor: number) -> number {
    retornar valor * 2
}
importar "utilidades.cs"
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();

        assert!(matches!(&program[0], Statement::Assign { constant: true, .. }));
        assert!(matches!(&program[2], Statement::While { .. }));
        assert!(matches!(&program[3], Statement::For { .. }));
        assert!(matches!(&program[4], Statement::Function(function)
            if function.name == "doble" && function.body.iter().any(|s| matches!(s, Statement::Return(_)))));
        assert!(matches!(&program[5], Statement::Import(path) if path == "utilidades.cs"));
    }

    #[test]
    fn parses_selective_imports_in_english_and_spanish() {
        let source = r#"
import { add, subtract } from "math"
importar { sumar, restar } desde "matematicas"
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();
        assert!(matches!(&program[0], Statement::ImportNames { path, names }
            if path == "math" && names == &vec!["add".to_owned(), "subtract".to_owned()]));
        assert!(matches!(&program[1], Statement::ImportNames { path, names }
            if path == "matematicas" && names == &vec!["sumar".to_owned(), "restar".to_owned()]));
    }

    #[test]
    fn parses_public_and_private_function_visibility() {
        let source = r#"
public fn visible() { return 1 }
private funcion internal() { retornar 2 }
fn legacy() { return 3 }
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();
        assert!(matches!(&program[0], Statement::Function(function) if function.is_public));
        assert!(matches!(&program[1], Statement::Function(function) if !function.is_public));
        assert!(matches!(&program[2], Statement::Function(function) if function.is_public));
    }

    #[test]
    fn parses_module_aliases_and_qualified_function_calls() {
        let source = "import \"matematicas\" como mate\nmostrar mate.sumar(20, 22)\n";
        let program = parse(lexer::lex(source).unwrap()).unwrap();
        assert!(matches!(&program[0], Statement::ImportAs { path, alias }
            if path == "matematicas" && alias == "mate"));
        assert!(matches!(&program[1], Statement::Print(Expr::Call(name, args))
            if name == "mate.sumar" && args.len() == 2));
    }

    #[test]
    fn parses_selective_import_symbol_aliases_in_english_and_spanish() {
        let source = r#"
import { add as sumar, subtract } from "math"
importar { multiplicar como producto } desde "matematicas"
"#;
        let program = parse(lexer::lex(source).unwrap()).unwrap();
        assert!(matches!(&program[0], Statement::ImportNames { path, names }
            if path == "math" && names == &vec!["add as sumar".to_owned(), "subtract".to_owned()]));
        assert!(matches!(&program[1], Statement::ImportNames { path, names }
            if path == "matematicas" && names == &vec!["multiplicar as producto".to_owned()]));
    }

    #[test]
    fn rejects_duplicate_local_names_in_selective_imports() {
        let source = r#"import { add as calc, subtract as calc } from "math""#;
        assert!(parse(lexer::lex(source).unwrap()).unwrap_err().contains("local function name"));
    }


}
