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
    Function(Vec<IrType>, Box<IrType>),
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
    ImportAs { path: String, alias: String },
    ImportNames { path: String, names: Vec<String> },
    Print(IrExpr),
    Function(IrFunction),
    Return(IrExpr),
    Throw(IrExpr),
    Break,
    Continue,
    TryCatch { body: Vec<IrStatement>, error_name: String, catch_body: Vec<IrStatement>, finally_body: Option<Vec<IrStatement>> },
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
    pub is_public: bool,
}

#[derive(Debug, Clone)]
pub struct IrExpr {
    pub kind: IrExprKind,
    pub ty: IrType,
}

#[derive(Debug, Clone)]
pub enum IrExprKind {
    Number(i64),
    Decimal(f64),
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
    Invoke(Box<IrExpr>, Vec<IrExpr>),
    Lambda(Vec<(String, IrType)>, Box<IrExpr>),
}

/// Lowers the parser AST into an explicit typed IR. This is deliberately a
/// semantic-preserving first stage; it does not emit machine code yet.
pub fn lower(program: &Program) -> Result<IrProgram, String> {
    let mut ir = IrProgram {
        statements: lower_statements(program)?,
    };
    propagate_types(&mut ir.statements);
    Ok(ir)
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
        Statement::ImportAs { path, alias } => IrStatement::ImportAs { path: path.clone(), alias: alias.clone() },
        Statement::ImportNames { path, names } => IrStatement::ImportNames { path: path.clone(), names: names.clone() },
        Statement::Print(value) => IrStatement::Print(lower_expr(value)?),
        Statement::Function(function) => IrStatement::Function(lower_function(function)?),
        Statement::Return(value) => IrStatement::Return(lower_expr(value)?),
        Statement::Throw(value) => IrStatement::Throw(lower_expr(value)?),
        Statement::Break => IrStatement::Break,
        Statement::Continue => IrStatement::Continue,
        Statement::TryCatch { body, error_name, catch_body, finally_body } => IrStatement::TryCatch {
            body: lower_statements(body)?,
            error_name: error_name.clone(),
            catch_body: lower_statements(catch_body)?,
            finally_body: finally_body.as_ref().map(|body| lower_statements(body)).transpose()?,
        },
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
        is_public: function.is_public,
    })
}

fn lower_expr(expression: &Expr) -> Result<IrExpr, String> {
    let (kind, ty) = match expression {
        Expr::Number(value) => (IrExprKind::Number(*value), IrType::Number),
        Expr::Decimal(value) => (IrExprKind::Decimal(*value), IrType::Number),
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
        Expr::Invoke(callee, arguments) => (
            IrExprKind::Invoke(
                Box::new(lower_expr(callee)?),
                arguments.iter().map(lower_expr).collect::<Result<Vec<_>, _>>()?,
            ),
            IrType::Any,
        ),
        Expr::Lambda(parameters, body) => {
            let parameters = parameters.iter().map(|parameter| (
                parameter.name.clone(),
                parameter.annotation.as_ref().map(IrType::from).unwrap_or(IrType::Any),
            )).collect::<Vec<_>>();
            let body = Box::new(lower_expr(body)?);
            let ty = IrType::Function(parameters.iter().map(|(_, ty)| ty.clone()).collect(), Box::new(body.ty.clone()));
            (IrExprKind::Lambda(parameters, body), ty)
        },
    };
    Ok(IrExpr { kind, ty })
}


/// A lightweight IR data-flow pass. It propagates types through assignments,
/// variable reads, collection indexing and calls with declared return types.
fn propagate_types(statements: &mut [IrStatement]) {
    use std::collections::HashMap;

    // Resolve function bodies before top-level expressions that may call them.
    // This makes inferred function contracts available regardless of where
    // the call appears in the source file.
    let mut functions: HashMap<String, IrType> = HashMap::new();
    for statement in statements.iter() {
        if let IrStatement::Function(function) = statement {
            functions.insert(function.name.clone(), function.return_type.clone());
        }
    }
    for statement in statements.iter_mut() {
        if let IrStatement::Function(function) = statement {
            let mut local = HashMap::new();
            for (name, ty) in &function.parameters {
                local.insert(name.clone(), ty.clone());
            }
            propagate_block(&mut function.body, &mut local, &functions);
            if function.return_type == IrType::Any {
                function.return_type = infer_return_type(&function.body);
            }
            functions.insert(function.name.clone(), function.return_type.clone());
        }
    }

    // Run the normal pass with all known function return contracts.
    propagate_block(statements, &mut HashMap::new(), &functions);
}

fn propagate_block(
    statements: &mut [IrStatement],
    variables: &mut std::collections::HashMap<String, IrType>,
    functions: &std::collections::HashMap<String, IrType>,
) {
    for statement in statements {
        match statement {
            IrStatement::Assign { name, ty, value, .. } => {
                propagate_expr(value, variables, functions);
                if ir_type_contains_any(ty) {
                    *ty = value.ty.clone();
                }
                variables.insert(name.clone(), ty.clone());
            }
            IrStatement::IndexAssign { name, index, value } => {
                propagate_expr(index, variables, functions);
                propagate_expr(value, variables, functions);
                if let Some(IrType::Array(item) | IrType::Map(item)) = variables.get(name) {
                    let _ = item;
                }
            }
            IrStatement::Print(value) | IrStatement::Return(value) |
            IrStatement::Throw(value) | IrStatement::Expression(value) => propagate_expr(value, variables, functions),
            IrStatement::Function(function) => {
                let mut local = std::collections::HashMap::new();
                for (name, ty) in &function.parameters { local.insert(name.clone(), ty.clone()); }
                propagate_block(&mut function.body, &mut local, functions);
                if function.return_type == IrType::Any {
                    function.return_type = infer_return_type(&function.body);
                }
            }
            IrStatement::TryCatch { body, error_name, catch_body, finally_body } => {
                let before = variables.clone();
                let mut try_variables = before.clone();
                let mut catch_variables = before.clone();
                catch_variables.insert(error_name.clone(), IrType::String);
                propagate_block(body, &mut try_variables, functions);
                propagate_block(catch_body, &mut catch_variables, functions);
                for (name, old) in before {
                    let a = try_variables.get(&name).unwrap_or(&old);
                    let b = catch_variables.get(&name).unwrap_or(&old);
                    variables.insert(name, join_ir_types(a.clone(), b.clone()));
                }
                if let Some(finally_body) = finally_body {
                    let before_finally = variables.clone();
                    let mut finally_variables = before_finally.clone();
                    propagate_block(finally_body, &mut finally_variables, functions);
                    for name in before_finally.keys() {
                        if let Some(ty) = finally_variables.get(name) {
                            variables.insert(name.clone(), ty.clone());
                        }
                    }
                }
            }
            IrStatement::If { condition, then_body, else_body } => {
                propagate_expr(condition, variables, functions);
                let before = variables.clone();
                let mut left = before.clone();
                let mut right = before.clone();
                propagate_block(then_body, &mut left, functions);
                propagate_block(else_body, &mut right, functions);
                for (name, old) in before {
                    let a = left.get(&name).unwrap_or(&old);
                    let b = right.get(&name).unwrap_or(&old);
                    variables.insert(name, join_ir_types(a.clone(), b.clone()));
                }
            }
            IrStatement::While { condition, body } => {
                propagate_expr(condition, variables, functions);
                let mut local = variables.clone();
                propagate_block(body, &mut local, functions);
                for (name, ty) in local {
                    if let Some(previous) = variables.get(&name).cloned() {
                        variables.insert(name, join_ir_types(previous, ty));
                    }
                }
            }
            IrStatement::For { name, iterable, body } => {
                propagate_expr(iterable, variables, functions);
                let item = match &iterable.ty {
                    IrType::Array(inner) => (**inner).clone(),
                    _ => IrType::Any,
                };
                let mut local = variables.clone();
                local.insert(name.clone(), item);
                propagate_block(body, &mut local, functions);
            }
            IrStatement::Import(_) | IrStatement::ImportAs { .. } | IrStatement::ImportNames { .. } | IrStatement::Break | IrStatement::Continue => {}
        }
    }
}

fn propagate_expr(
    expression: &mut IrExpr,
    variables: &std::collections::HashMap<String, IrType>,
    functions: &std::collections::HashMap<String, IrType>,
) {
    match &mut expression.kind {
        IrExprKind::Variable(name) => {
            expression.ty = variables.get(name).cloned().unwrap_or(IrType::Any);
        }
        IrExprKind::Array(items) => {
            for item in items.iter_mut() { propagate_expr(item, variables, functions); }
            let first = items.first().map(|item| item.ty.clone()).unwrap_or(IrType::Any);
            let inner = items.iter().fold(first, |ty, item| join_ir_types(ty, item.ty.clone()));
            expression.ty = IrType::Array(Box::new(inner));
        }
        IrExprKind::Map(entries) => {
            for (key, value) in entries.iter_mut() {
                propagate_expr(key, variables, functions);
                propagate_expr(value, variables, functions);
            }
            let first = entries.first().map(|(_, value)| value.ty.clone()).unwrap_or(IrType::Any);
            let inner = entries.iter().fold(first, |ty, (_, value)| join_ir_types(ty, value.ty.clone()));
            expression.ty = IrType::Map(Box::new(inner));
        }
        IrExprKind::Index(collection, index) => {
            propagate_expr(collection, variables, functions);
            propagate_expr(index, variables, functions);
            expression.ty = match &collection.ty {
                IrType::Array(inner) | IrType::Map(inner) => (**inner).clone(),
                _ => IrType::Any,
            };
        }
        IrExprKind::Unary(_, value) => propagate_expr(value, variables, functions),
        IrExprKind::Binary(left, _, right) => {
            propagate_expr(left, variables, functions);
            propagate_expr(right, variables, functions);
        }
        IrExprKind::Lambda(parameters, body) => {
            let mut local = variables.clone();
            for (name, ty) in parameters.iter() {
                local.insert(name.clone(), ty.clone());
            }
            propagate_expr(body, &local, functions);
            expression.ty = IrType::Function(
                parameters.iter().map(|(_, ty)| ty.clone()).collect(),
                Box::new(body.ty.clone()),
            );
        }
        IrExprKind::Invoke(callee, arguments) => {
            propagate_expr(callee, variables, functions);
            for argument in arguments.iter_mut() {
                propagate_expr(argument, variables, functions);
            }
            expression.ty = match &callee.ty {
                IrType::Function(_, result) => (**result).clone(),
                _ => IrType::Any,
            };
        }
        IrExprKind::Call(name, arguments) => {
            for argument in arguments.iter_mut() { propagate_expr(argument, variables, functions); }
            expression.ty = functions.get(name).cloned().unwrap_or_else(|| match name.as_str() {
                "map" | "mapear" => match arguments.get(1).map(|value| &value.ty) {
                    Some(IrType::Function(_, result)) => IrType::Array(result.clone()),
                    _ => IrType::Array(Box::new(IrType::Any)),
                },
                "filter" | "filtrar" => arguments.first().map(|value| value.ty.clone()).unwrap_or(IrType::Array(Box::new(IrType::Any))),
                "each" | "for_each" | "para_cada" => IrType::Null,
                "reduce" | "reducir" => match arguments.get(2).map(|value| &value.ty) {
                    Some(IrType::Function(_, result)) => (**result).clone(),
                    _ => IrType::Any,
                },
                "len" | "sum" | "suma" | "average" | "promedio" => IrType::Number,
                "range" => IrType::Array(Box::new(IrType::Number)),
                "reverse" | "invertir" | "slice" | "subarreglo" | "sort" | "ordenar" | "unique" | "unicos" =>
                    arguments.first().map(|argument| argument.ty.clone()).unwrap_or(IrType::Any),
                "args" | "argumentos" | "list_dir" | "listar_carpeta" => IrType::Array(Box::new(IrType::String)),
                "argc" | "cantidad_argumentos" => IrType::Number,
                "read_text" | "leer_texto" => IrType::String,
                "write_text" | "escribir_texto" | "append_text" | "anexar_texto" |
                "file_exists" | "existe_archivo" | "create_dir" | "crear_carpeta" |
                "delete_file" | "eliminar_archivo" => IrType::Boolean,
                "type" | "join" | "page" | "text" | "h1" | "h2" | "h3" | "p" |
                "span" | "strong" | "em" | "code" | "li" | "button" | "small" |
                "label" | "style" | "stylesheet" | "script" | "a" | "img" => IrType::String,
                "contains" => IrType::Boolean,
                _ => IrType::Any,
            });
        }
        IrExprKind::Number(_) | IrExprKind::Decimal(_) | IrExprKind::String(_) | IrExprKind::Boolean(_) | IrExprKind::Null => {}
    }
}

fn infer_return_type(body: &[IrStatement]) -> IrType {
    for statement in body {
        match statement {
            IrStatement::Return(value) => return value.ty.clone(),
            IrStatement::If { then_body, else_body, .. } => {
                let left = infer_return_type(then_body);
                let right = infer_return_type(else_body);
                if left != IrType::Any || right != IrType::Any {
                    return join_ir_types(left, right);
                }
            }
            IrStatement::TryCatch { body, catch_body, finally_body, .. } => {
                let left = infer_return_type(body);
                let right = infer_return_type(catch_body);
                let branches = if left == IrType::Any {
                    right
                } else if right == IrType::Any {
                    left
                } else {
                    join_ir_types(left, right)
                };
                let cleanup = finally_body.as_ref()
                    .map(|body| infer_return_type(body))
                    .unwrap_or(IrType::Any);
                if branches == IrType::Any && cleanup != IrType::Any {
                    return cleanup;
                }
                if branches != IrType::Any && cleanup != IrType::Any {
                    return join_ir_types(branches, cleanup);
                }
                if branches != IrType::Any {
                    return branches;
                }
            }
            _ => {}
        }
    }
    IrType::Any
}

fn ir_type_contains_any(ty: &IrType) -> bool {
    match ty {
        IrType::Any => true,
        IrType::Array(inner) | IrType::Map(inner) => ir_type_contains_any(inner),
        _ => false,
    }
}

fn join_ir_types(left: IrType, right: IrType) -> IrType {
    if left == right { return left; }
    match (left, right) {
        (IrType::Array(a), IrType::Array(b)) => IrType::Array(Box::new(join_ir_types(*a, *b))),
        (IrType::Map(a), IrType::Map(b)) => IrType::Map(Box::new(join_ir_types(*a, *b))),
        _ => IrType::Any,
    }
}

#[cfg(test)]
mod tests {
    use super::{lower, IrExprKind, IrStatement, IrType};
    use crate::{lexer, parser};

    #[test]
    fn lowers_throw_expression_into_ir() {
        let program = parser::parse(lexer::lex(r#"throw "failure""#).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        assert!(matches!(&ir.statements[0], IrStatement::Throw(value) if value.ty == IrType::String));
    }

    #[test]
    fn lowers_try_catch_and_tracks_error_type() {
        let source = r#"
try {
    value = read_text("data.txt")
} catch error {
    value = error
}
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        match &ir.statements[0] {
            IrStatement::TryCatch { error_name, body, catch_body, .. } => {
                assert_eq!(error_name, "error");
                assert_eq!(body.len(), 1);
                assert_eq!(catch_body.len(), 1);
                assert!(matches!(&catch_body[0], IrStatement::Assign { ty: IrType::String, .. }));
            }
            _ => panic!("expected try/catch IR"),
        }
    }
    #[test]
    fn lowers_lambdas_invocations_and_callback_result_types() {
        let source = r#"
double = fn (value: number) => value * 2
direct = (fn (value: number) => value + 1)(4)
mapped = map([1, 2, 3], fn (value) => value * 2)
filtered = filter([1, 2, 3], fn (value) => value > 1)
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        assert!(matches!(
            &ir.statements[0],
            IrStatement::Assign { value, ty: IrType::Function(_, result), .. }
                if matches!(&value.kind, IrExprKind::Lambda(_, _)) && **result == IrType::Number
        ));
        assert!(matches!(
            &ir.statements[1],
            IrStatement::Assign { value, ty: IrType::Number, .. }
                if matches!(&value.kind, IrExprKind::Invoke(_, _))
        ));
        assert!(matches!(
            &ir.statements[2],
            IrStatement::Assign { ty: IrType::Array(inner), .. } if **inner == IrType::Number
        ));
        assert!(matches!(
            &ir.statements[3],
            IrStatement::Assign { ty: IrType::Array(inner), .. } if **inner == IrType::Number
        ));
    }

    #[test]
    fn infers_file_and_argument_builtin_types_in_ir() {
        let source = r#"
content = read_text("data.txt")
entries = list_dir()
saved = write_text("out.txt", content)
count = argc()
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        let types = ir.statements.iter().filter_map(|statement| match statement {
            IrStatement::Assign { name, ty, .. } => Some((name.as_str(), ty.clone())),
            _ => None,
        }).collect::<std::collections::HashMap<_, _>>();
        assert_eq!(types.get("content"), Some(&IrType::String));
        assert_eq!(types.get("entries"), Some(&IrType::Array(Box::new(IrType::String))));
        assert_eq!(types.get("saved"), Some(&IrType::Boolean));
        assert_eq!(types.get("count"), Some(&IrType::Number));
    }
    #[test]
    fn propagates_types_for_collection_helpers() {
        let source = r#"
values = [3, 1, 2]
sorted = sort(values)
reversed = reverse(sorted)
part = slice(reversed, 0, 2)
total = sum(part)
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        assert!(matches!(&ir.statements[1], IrStatement::Assign { ty: IrType::Array(_), .. }));
        assert!(matches!(&ir.statements[3], IrStatement::Assign { ty: IrType::Array(_), .. }));
        assert!(matches!(&ir.statements[4], IrStatement::Assign { ty: IrType::Number, .. }));
    }

    #[test]
    fn infers_range_calls_as_numeric_arrays_in_ir() {
        let program = parser::parse(lexer::lex("values = range(5)").unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        match &ir.statements[0] {
            IrStatement::Assign { ty, value, .. } => {
                assert_eq!(*ty, IrType::Array(Box::new(IrType::Number)));
                assert_eq!(value.ty, IrType::Array(Box::new(IrType::Number)));
            }
            _ => panic!("expected assignment IR"),
        }
    }
    #[test]
    fn lowers_decimal_literals_as_numeric_ir_values() {
        let program = parser::parse(lexer::lex(r#"let price = 19.99"#).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        match &ir.statements[0] {
            IrStatement::Assign { ty, value, .. } => {
                assert_eq!(*ty, IrType::Number);
                assert!(matches!(&value.kind, IrExprKind::Decimal(number) if *number == 19.99));
            }
            _ => panic!("expected decimal assignment"),
        }
    }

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
    fn infers_function_return_type_from_finally() {
        let source = r#"
fn result() {
    try {
        print("work")
    } catch error {
        print(error)
    } finally {
        return "clean"
    }
}
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        match &ir.statements[0] {
            IrStatement::Function(function) => assert_eq!(function.return_type, IrType::String),
            _ => panic!("expected function IR"),
        }
    }

    #[test]
    fn lowers_finally_blocks_into_typed_ir() {
        let source = r#"
try {
    print("work")
} catch error {
    print(error)
} finally {
    throw "cleanup"
}
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        match &ir.statements[0] {
            IrStatement::TryCatch { finally_body: Some(body), .. } => {
                assert_eq!(body.len(), 1);
                assert!(matches!(&body[0], IrStatement::Throw(_)));
            }
            _ => panic!("expected try/catch/finally IR"),
        }
    }

    #[test]
    fn lowers_break_and_continue_statements() {
        let source = r#"
for item in [1, 2] {
    if item == 1 {
        continue
    }
    break
}
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        match &ir.statements[0] {
            IrStatement::For { body, .. } => {
                match &body[0] {
                    IrStatement::If { then_body, .. } => assert!(matches!(&then_body[0], IrStatement::Continue)),
                    _ => panic!("expected if IR"),
                }
                assert!(matches!(&body[1], IrStatement::Break));
            }
            _ => panic!("expected for IR"),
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

    #[test]
    fn propagates_types_through_variables_calls_and_collection_indexes() {
        let source = r#"
let count: number = 4
next = count + 2
fn triple(value: number) -> number {
    return value * 3
}
result = triple(next)
items = [result, count]
picked = items[0]
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let ir = lower(&program).unwrap();
        for index in [0usize, 1, 3, 5] {
            match &ir.statements[index] {
                IrStatement::Assign { ty, .. } => assert_eq!(*ty, IrType::Number, "statement {index}"),
                _ => panic!("expected assignment"),
            }
        }
        match &ir.statements[4] {
            IrStatement::Assign { ty, .. } => {
                assert_eq!(*ty, IrType::Array(Box::new(IrType::Number)));
            }
            _ => panic!("expected array assignment"),
        }
    }

}
