use crate::parser::{BinaryOp, Expr, Function, Program, Statement, TypeName, UnaryOp};

/// Types carried by CS's compiler-facing intermediate representation.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum IrType {
    Number,
    String,
    Boolean,
    Null,
    Array(Box<IrType>),
    Map(Box<IrType>),
    Any,
}

impl From<&TypeName> for IrType {
    fn from(value: &TypeName) -> Self {
        match value {
            TypeName::Number => Self::Number,
            TypeName::String => Self::String,
            TypeName::Boolean => Self::Boolean,
            TypeName::Null => Self::Null,
            TypeName::Array(inner) => Self::Array(Box::new(Self::from(inner.as_ref()))),
            TypeName::Map(inner) => Self::Map(Box::new(Self::from(inner.as_ref()))),
            TypeName::Any => Self::Any,
        }
    }
}

#[derive(Debug, Clone)]
pub struct IrProgram {
    pub statements: Vec<IrStatement>,
}

#[derive(Debug, Clone)]
pub enum IrStatement {
    Assign { name: String, constant: bool, ty: IrType, value: IrExpr },
    IndexAssign { name: String, index: IrExpr, value: IrExpr },
    Import(String),
    Print(IrExpr),
    Function(IrFunction),
    Return(IrExpr),
    If { condition: IrExpr, then_body: Vec<IrStatement>, else_body: Vec<IrStatement> },
    While { condition: IrExpr, body: Vec<IrStatement> },
    For { name: String, iterable: IrExpr, body: Vec<IrStatement> },
    Expression(IrExpr),
}

#[derive(Debug, Clone)]
pub struct IrFunction {
    pub name: String,
    pub parameters: Vec<(String, IrType)>,
    /// Unannotated returns stay dynamic until semantic analysis supplies a contract.
    pub return_type: IrType,
    pub body: Vec<IrStatement>,
}

#[derive(Debug, Clone)]
pub struct IrExpr {
    pub kind: IrExprKind,
    pub ty: IrType,
}

#[derive(Debug, Clone)]
pub enum IrExprKind {
    Number(i64),
    String(String),
    Boolean(bool),
    Null,
    Variable(String),
    Array(Vec<IrExpr>),
    Map(Vec<(IrExpr, IrExpr)>),
    Index(Box<IrExpr>, Box<IrExpr>),
    Unary(UnaryOp, Box<IrExpr>),
    Binary(Box<IrExpr>, BinaryOp, Box<IrExpr>),
    Call(String, Vec<IrExpr>),
}

/// Lowers the parser AST into an explicit typed IR. This is deliberately a
/// semantic-preserving first stage; it does not emit machine code yet.
pub fn lower(program: &Program) -> Result<IrProgram, String> {
    Ok(IrProgram {
        statements: lower_statements(program)?,
    })
}

fn lower_statements(statements: &[Statement]) -> Result<Vec<IrStatement>, String> {
    statements.iter().map(lower_statement).collect()
}

fn lower_statement(statement: &Statement) -> Result<IrStatement, String> {
    Ok(match statement {
        Statement::Assign { name, value, constant, annotation } => {
            let value = lower_expr(value)?;
            let ty = annotation.as_ref().map(IrType::from).unwrap_or_else(|| value.ty.clone());
            IrStatement::Assign { name: name.clone(), constant: *constant, ty, value }
        }
        Statement::IndexAssign { name, index, value } => IrStatement::IndexAssign {
            name: name.clone(), index: lower_expr(index)?, value: lower_expr(value)?,
        },
        Statement::Import(path) => IrStatement::Import(path.clone()),
        Statement::Print(value) => IrStatement::Print(lower_expr(value)?),
        Statement::Function(function) => IrStatement::Function(lower_function(function)?),
        Statement::Return(value) => IrStatement::Return(lower_expr(value)?),
        Statement::If { condition, then_body, else_body } => IrStatement::If {
            condition: lower_expr(condition)?,
            then_body: lower_statements(then_body)?,
            else_body: lower_statements(else_body)?,
        },
        Statement::While { condition, body } => IrStatement::While {
            condition: lower_expr(condition)?,
            body: lower_statements(body)?,
        },
        Statement::For { name, end, body } => IrStatement::For {
            name: name.clone(), iterable: lower_expr(end)?, body: lower_statements(body)?,
        },
        Statement::Expression(value) => IrStatement::Expression(lower_expr(value)?),
    })
}

fn lower_function(function: &Function) -> Result<IrFunction, String> {
    Ok(IrFunction {
        name: function.name.clone(),
        parameters: function.params.iter().map(|parameter| (
            parameter.name.clone(),
            parameter.annotation.as_ref().map(IrType::from).unwrap_or(IrType::Any),
        )).collect(),
        return_type: function.return_type.as_ref().map(IrType::from).unwrap_or(IrType::Any),
        body: lower_statements(&function.body)?,
    })
}

fn lower_expr(expression: &Expr) -> Result<IrExpr, String> {
    let (kind, ty) = match expression {
        Expr::Number(value) => (IrExprKind::Number(*value), IrType::Number),
        Expr::String(value) => (IrExprKind::String(value.clone()), IrType::String),
        Expr::Bool(value) => (IrExprKind::Boolean(*value), IrType::Boolean),
        Expr::Null => (IrExprKind::Null, IrType::Null),
        Expr::Variable(name) => (IrExprKind::Variable(name.clone()), IrType::Any),
        Expr::Array(items) => {
            let items = items.iter().map(lower_expr).collect::<Result<Vec<_>, _>>()?;
            let item_type = items.first().map(|item| item.ty.clone()).unwrap_or(IrType::Any);
            let item_type = if items.iter().all(|item| item.ty == item_type) { item_type } else { IrType::Any };
            (IrExprKind::Array(items), IrType::Array(Box::new(item_type)))
        }
        Expr::Map(entries) => {
            let entries = entries.iter().map(|(key, value)| Ok((lower_expr(key)?, lower_expr(value)?)))
                .collect::<Result<Vec<_>, String>>()?;
            let value_type = entries.first().map(|(_, value)| value.ty.clone()).unwrap_or(IrType::Any);
            let value_type = if entries.iter().all(|(_, value)| value.ty == value_type) { value_type } else { IrType::Any };
            (IrExprKind::Map(entries), IrType::Map(Box::new(value_type)))
        }
        Expr::Index(collection, index) => (
            IrExprKind::Index(Box::new(lower_expr(collection)?), Box::new(lower_expr(index)?)),
            IrType::Any,
        ),
        Expr::Unary(operator, value) => {
            let ty = match operator { UnaryOp::Negate => IrType::Number, UnaryOp::Not => IrType::Boolean };
            (IrExprKind::Unary(operator.clone(), Box::new(lower_expr(value)?)), ty)
        }
        Expr::Binary(left, operator, right) => {
            let ty = match operator {
                BinaryOp::Equal | BinaryOp::NotEqual | BinaryOp::Less | BinaryOp::LessEqual |
                BinaryOp::Greater | BinaryOp::GreaterEqual | BinaryOp::And | BinaryOp::Or => IrType::Boolean,
                BinaryOp::Add if matches!(left.as_ref(), Expr::String(_)) => IrType::String,
                BinaryOp::Add | BinaryOp::Subtract | BinaryOp::Multiply | BinaryOp::Divide |
                BinaryOp::Remainder => IrType::Number,
            };
            (IrExprKind::Binary(Box::new(lower_expr(left)?), operator.clone(), Box::new(lower_expr(right)?)), ty)
        }
        Expr::Call(name, arguments) => (
            IrExprKind::Call(name.clone(), arguments.iter().map(lower_expr).collect::<Result<Vec<_>, _>>()?),
            IrType::Any,
        ),
    };
    Ok(IrExpr { kind, ty })
}

#[cfg(test)]
mod tests {
    use super::{lower, IrExprKind, IrStatement, IrType};
    use crate::{lexer, parser};

    #[test]
    fn lowers_typed_declarations_and_functions() {
        let source = r#"
let score: number = 42
fn greet(name: string) -> string {
    return "Hello, " + name
}
print(score)
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        match &ir.statements[0] {
            IrStatement::Assign { ty, value, .. } => {
                assert_eq!(*ty, IrType::Number);
                assert_eq!(value.ty, IrType::Number);
            }
            _ => panic!("expected assignment IR"),
        }
        match &ir.statements[1] {
            IrStatement::Function(function) => {
                assert_eq!(function.parameters[0].1, IrType::String);
                assert_eq!(function.return_type, IrType::String);
            }
            _ => panic!("expected function IR"),
        }
    }

    #[test]
    fn lowers_nested_collections_and_control_flow() {
        let source = r#"
items = [1, 2, 3]
if true {
    print(items[0])
} else {
    print(null)
}
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        match &ir.statements[0] {
            IrStatement::Assign { value, .. } => match &value.kind {
                IrExprKind::Array(values) => assert_eq!(values.len(), 3),
                _ => panic!("expected array IR"),
            },
            _ => panic!("expected assignment IR"),
        }
        assert!(matches!(&ir.statements[1], IrStatement::If { .. }));
    }
}
