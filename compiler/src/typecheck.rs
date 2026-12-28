use std::collections::HashMap;

use crate::parser::{BinaryOp, Expr, Function, Program, Statement, TypeName, UnaryOp};

#[derive(Debug, Clone, PartialEq)]
enum Type {
    Number,
    String,
    Bool,
    Null,
    Array(Box<Type>),
    Map(Box<Type>),
    Function(Vec<Type>, Box<Type>),
    Any,
    Unknown,
}

impl Type {
    fn label(&self) -> String {
        match self {
            Type::Number => "number".into(),
            Type::String => "string".into(),
            Type::Bool => "boolean".into(),
            Type::Null => "null".into(),
            Type::Array(inner) => format!("array<{}>", inner.label()),
            Type::Map(inner) => format!("map<string, {}>", inner.label()),
            Type::Function(params, result) => format!("function({}) -> {}", params.iter().map(Type::label).collect::<Vec<_>>().join(", "), result.label()),
            Type::Any => "any".into(),
            Type::Unknown => "unknown".into(),
        }
    }

    fn from_name(name: &TypeName) -> Type {
        match name {
            TypeName::Number => Type::Number,
            TypeName::String => Type::String,
            TypeName::Boolean => Type::Bool,
            TypeName::Null => Type::Null,
            TypeName::Array(inner) => Type::Array(Box::new(Self::from_name(inner))),
            TypeName::Map(inner) => Type::Map(Box::new(Self::from_name(inner))),
            TypeName::Any => Type::Any,
        }
    }

    fn resolve_unknown(&mut self) {
        if *self == Type::Unknown {
            *self = Type::Any;
            return;
        }
        match self {
            Type::Array(inner) | Type::Map(inner) => inner.resolve_unknown(),
            Type::Function(params, result) => {
                for parameter in params { parameter.resolve_unknown(); }
                result.resolve_unknown();
            }
            _ => {}
        }
    }

    fn join(left: Type, right: Type) -> Type {
        if left == Type::Unknown { return right; }
        if right == Type::Unknown { return left; }
        if left == right { return left; }
        match (left, right) {
            (Type::Array(a), Type::Array(b)) => Type::Array(Box::new(Self::join(*a, *b))),
            (Type::Map(a), Type::Map(b)) => Type::Map(Box::new(Self::join(*a, *b))),
            (Type::Function(a_params, a_result), Type::Function(b_params, b_result)) if a_params.len() == b_params.len() => {
                Type::Function(a_params.into_iter().zip(b_params).map(|(a, b)| Self::join(a, b)).collect(), Box::new(Self::join(*a_result, *b_result)))
            },
            _ => Type::Any,
        }
    }

    fn accepts(&self, expected: &Type) -> bool {
        match (self, expected) {
            (Type::Unknown, _) | (_, Type::Unknown) => true,
            (Type::Any, Type::Array(_) | Type::Map(_)) => false,
            (Type::Any, _) | (_, Type::Any) => true,
            (Type::Array(found), Type::Array(expected)) => found.accepts_item(expected),
            (Type::Map(found), Type::Map(expected)) => found.accepts_item(expected),
            (Type::Function(found_params, found_result), Type::Function(expected_params, expected_result)) => {
                found_params.len() == expected_params.len()
                    && found_params.iter().zip(expected_params).all(|(found, expected)| found.accepts(expected))
                    && found_result.accepts(expected_result)
            },
            _ => self == expected,
        }
    }

    fn accepts_item(&self, expected: &Type) -> bool {
        match (self, expected) {
            (Type::Unknown, _) | (_, Type::Unknown) => true,
            (_, Type::Any) => true,
            (Type::Any, _) => false,
            (Type::Array(found), Type::Array(expected)) => found.accepts_item(expected),
            (Type::Map(found), Type::Map(expected)) => found.accepts_item(expected),
            (Type::Function(found_params, found_result), Type::Function(expected_params, expected_result)) => {
                found_params.len() == expected_params.len()
                    && found_params.iter().zip(expected_params).all(|(found, expected)| found.accepts(expected))
                    && found_result.accepts(expected_result)
            },
            _ => self == expected,
        }
    }
}

#[derive(Default, Clone)]
struct Environment {
    variables: HashMap<String, Type>,
    declared: HashMap<String, Type>,
}

impl Environment {
    fn get(&self, name: &str) -> Result<Type, String> {
        self.variables.get(name).cloned()
            .ok_or_else(|| format!("undefined variable '{name}'"))
    }

    fn set(&mut self, name: String, value: Type) {
        if let Some(declared) = self.declared.get(&name) {
            self.variables.insert(name, declared.clone());
        } else {
            self.variables.insert(name, value);
        }
    }

    fn set_shadow(&mut self, name: String, value: Type) {
        self.declared.remove(&name);
        self.variables.insert(name, value);
    }

    fn declare(&mut self, name: String, expected: Type, actual: Type) -> Result<(), String> {
        require_type(&actual, &expected, &format!("declaration of '{name}'"))?;
        self.declared.insert(name.clone(), expected.clone());
        self.variables.insert(name, expected);
        Ok(())
    }

    fn assign(&mut self, name: String, actual: Type) -> Result<(), String> {
        if let Some(expected) = self.declared.get(&name) {
            require_type(&actual, expected, &format!("assignment to '{name}'"))?;
            self.variables.insert(name, expected.clone());
        } else {
            self.variables.insert(name, actual);
        }
        Ok(())
    }

    fn merge_existing(&mut self, before: &Environment, left: &Environment, right: &Environment) {
        for (name, old_type) in &before.variables {
            if let Some(declared) = before.declared.get(name) {
                self.variables.insert(name.clone(), declared.clone());
                continue;
            }
            let left_type = left.variables.get(name).cloned().unwrap_or_else(|| old_type.clone());
            let right_type = right.variables.get(name).cloned().unwrap_or_else(|| old_type.clone());
            self.variables.insert(name.clone(), Type::join(left_type, right_type));
        }
    }

    fn merge_loop(&mut self, before: &Environment, after: &Environment) {
        for (name, old_type) in &before.variables {
            if let Some(declared) = before.declared.get(name) {
                self.variables.insert(name.clone(), declared.clone());
                continue;
            }
            let next_type = after.variables.get(name).cloned().unwrap_or_else(|| old_type.clone());
            self.variables.insert(name.clone(), Type::join(old_type.clone(), next_type));
        }
    }
}

pub fn check(program: &Program) -> Result<(), String> {
    let mut functions = HashMap::new();
    for statement in program {
        if let Statement::Function(function) = statement {
            if functions.insert(function.name.clone(), function.clone()).is_some() {
                return Err(format!("function '{}' is already defined", function.name));
            }
        }
    }

    // Start unannotated functions as Unknown, then refine their signatures until
    // calls between functions and recursive base cases reach a stable result.
    let mut inferred_returns = functions.iter().map(|(name, function)| {
        let inferred = function.return_type.as_ref()
            .map(Type::from_name)
            .unwrap_or(Type::Unknown);
        (name.clone(), inferred)
    }).collect::<HashMap<_, _>>();

    let max_passes = functions.len().saturating_mul(2).saturating_add(2);
    for _ in 0..max_passes {
        let previous = inferred_returns.clone();
        for function in functions.values() {
            if function.return_type.is_some() {
                continue;
            }
            let mut returns = Vec::new();
            check_function(function, &functions, &previous, None, &mut returns)?;
            inferred_returns.insert(
                function.name.clone(),
                infer_function_return(function, returns),
            );
        }
        if inferred_returns == previous {
            break;
        }
    }

    // A return type that cannot be resolved (for example, a pure recursive
    // cycle with no concrete base value) remains dynamic instead of leaking
    // an internal inference-only type into normal checking.
    for inferred in inferred_returns.values_mut() {
        inferred.resolve_unknown();
    }

    // Validate every function once more with the final inferred contracts.
    for function in functions.values() {
        let expected_return = function.return_type.as_ref()
            .map(Type::from_name)
            .or_else(|| inferred_returns.get(&function.name).cloned());
        let mut returns = Vec::new();
        check_function(
            function,
            &functions,
            &inferred_returns,
            expected_return.as_ref(),
            &mut returns,
        )?;
    }

    let mut environment = Environment::default();
    let mut returns = Vec::new();
    check_statements(
        program,
        &mut environment,
        &functions,
        &inferred_returns,
        false,
        None,
        0,
        &mut returns,
    )?;
    Ok(())
}

fn infer_function_return(function: &Function, returns: Vec<Type>) -> Type {
    let inferred = returns.into_iter().reduce(Type::join).unwrap_or(Type::Null);
    if block_always_returns(&function.body) {
        inferred
    } else {
        Type::join(inferred, Type::Null)
    }
}

fn block_always_returns(statements: &[Statement]) -> bool {
    for statement in statements {
        match statement {
            Statement::Return(_) => return true,
            Statement::If { then_body, else_body, .. }
                if block_always_returns(then_body) && block_always_returns(else_body) =>
            {
                return true;
            }
            Statement::TryCatch { finally_body: Some(finally_body), .. }
                if block_always_returns(finally_body) =>
            {
                return true;
            }
            Statement::TryCatch { body, catch_body, .. }
                if block_always_returns(body) && block_always_returns(catch_body) =>
            {
                return true;
            }
            _ => {}
        }
    }
    false
}

fn check_function(
    function: &Function,
    functions: &HashMap<String, Function>,
    inferred_returns: &HashMap<String, Type>,
    expected_return: Option<&Type>,
    returns: &mut Vec<Type>,
) -> Result<(), String> {
    let mut environment = Environment::default();
    for parameter in &function.params {
        let parameter_type = parameter.annotation.as_ref()
            .map(Type::from_name)
            .unwrap_or(Type::Any);
        if parameter.annotation.is_some() {
            environment.declare(parameter.name.clone(), parameter_type.clone(), parameter_type)?;
        } else {
            environment.set(parameter.name.clone(), parameter_type);
        }
    }
    check_statements(
        &function.body,
        &mut environment,
        functions,
        inferred_returns,
        true,
        expected_return,
        0,
        returns,
    )
}

fn check_statements(
    statements: &[Statement],
    environment: &mut Environment,
    functions: &HashMap<String, Function>,
    inferred_returns: &HashMap<String, Type>,
    inside_function: bool,
    expected_return: Option<&Type>,
    loop_depth: usize,
    returns: &mut Vec<Type>,
) -> Result<(), String> {
    for statement in statements {
        match statement {
            Statement::Assign { name, value, annotation, .. } => {
                let inferred = infer(value, environment, functions, inferred_returns)?;
                if let Some(annotation) = annotation {
                    environment.declare(name.clone(), Type::from_name(annotation), inferred)?;
                } else {
                    environment.assign(name.clone(), inferred)?;
                }
            }
            Statement::IndexAssign { name, index, value } => {
                let collection_type = environment.get(name)?;
                let index_type = infer(index, environment, functions, inferred_returns)?;
                let value_type = infer(value, environment, functions, inferred_returns)?;
                match collection_type {
                    Type::Array(item_type) => {
                        require_type(&index_type, &Type::Number, "array index")?;
                        require_type(&value_type, &item_type, "array item assignment")?;
                    }
                    Type::Map(item_type) => {
                        require_type(&index_type, &Type::String, "map key")?;
                        require_type(&value_type, &item_type, "map value assignment")?;
                    }
                    Type::Any | Type::Unknown => {}
                    other => return Err(format!(
                        "cannot assign by index: expected array or map, found {}",
                        other.label()
                    )),
                }
            }
            Statement::Import(_) | Statement::ImportAs { .. } | Statement::ImportNames { .. } | Statement::Function(_) => {}
            Statement::Print(value) | Statement::Expression(value) | Statement::Throw(value) => {
                infer(value, environment, functions, inferred_returns)?;
            }
            Statement::Break | Statement::Continue => {
                if loop_depth == 0 {
                    return Err("break and continue can only be used inside a loop".into());
                }
            }
            Statement::Return(value) => {
                if !inside_function {
                    return Err("'return' can only be used inside a function".into());
                }
                let actual = infer(value, environment, functions, inferred_returns)?;
                returns.push(actual.clone());
                if let Some(expected) = expected_return {
                    require_type(&actual, expected, "function return")?;
                }
            }
            Statement::TryCatch { body, error_name, catch_body, finally_body } => {
                let before = environment.clone();
                let mut try_environment = before.clone();
                let mut catch_environment = before.clone();
                catch_environment.set_shadow(error_name.clone(), Type::String);
                check_statements(body, &mut try_environment, functions, inferred_returns, inside_function, expected_return, loop_depth, returns)?;
                check_statements(catch_body, &mut catch_environment, functions, inferred_returns, inside_function, expected_return, loop_depth, returns)?;
                environment.merge_existing(&before, &try_environment, &catch_environment);

                if let Some(finally_body) = finally_body {
                    let before_finally = environment.clone();
                    let mut finally_environment = before_finally.clone();
                    check_statements(finally_body, &mut finally_environment, functions, inferred_returns, inside_function, expected_return, loop_depth, returns)?;
                    // finally has its own runtime scope: assignments to existing
                    // variables persist, but new local declarations do not escape.
                    for name in before_finally.variables.keys() {
                        if let Some(ty) = finally_environment.variables.get(name) {
                            environment.variables.insert(name.clone(), ty.clone());
                        }
                    }
                }
            }
            Statement::If { condition, then_body, else_body } => {
                let condition_type = infer(condition, environment, functions, inferred_returns)?;
                require_type(&condition_type, &Type::Bool, "if condition")?;

                let before = environment.clone();
                let mut then_environment = before.clone();
                let mut else_environment = before.clone();
                check_statements(then_body, &mut then_environment, functions, inferred_returns, inside_function, expected_return, loop_depth, returns)?;
                check_statements(else_body, &mut else_environment, functions, inferred_returns, inside_function, expected_return, loop_depth, returns)?;
                environment.merge_existing(&before, &then_environment, &else_environment);
            }
            Statement::While { condition, body } => {
                let condition_type = infer(condition, environment, functions, inferred_returns)?;
                require_type(&condition_type, &Type::Bool, "while condition")?;

                let before = environment.clone();
                let mut after = before.clone();
                check_statements(body, &mut after, functions, inferred_returns, inside_function, expected_return, loop_depth + 1, returns)?;
                environment.merge_loop(&before, &after);
            }
            Statement::For { name, end, body } => {
                let iterable_type = infer(end, environment, functions, inferred_returns)?;
                let item_type = match iterable_type {
                    Type::Number => Type::Number,
                    Type::Array(item) => *item,
                    Type::Map(_) | Type::String => Type::String,
                    Type::Any => Type::Any,
                    Type::Unknown => Type::Unknown,
                    other => return Err(format!(
                        "for expects an integer, array, map, or string; found {}",
                        other.label()
                    )),
                };
                let mut loop_environment = environment.clone();
                loop_environment.set_shadow(name.clone(), item_type);
                check_statements(body, &mut loop_environment, functions, inferred_returns, inside_function, expected_return, loop_depth + 1, returns)?;
            }
        }
    }
    Ok(())
}

fn require_type(actual: &Type, expected: &Type, context: &str) -> Result<(), String> {
    if actual.accepts(expected) {
        Ok(())
    } else {
        Err(format!(
            "type error in {context}: expected {}, found {}",
            expected.label(),
            actual.label()
        ))
    }
}

fn infer(
    expression: &Expr,
    environment: &Environment,
    functions: &HashMap<String, Function>,
    inferred_returns: &HashMap<String, Type>,
) -> Result<Type, String> {
    match expression {
        Expr::Number(_) | Expr::Decimal(_) => Ok(Type::Number),
        Expr::String(_) => Ok(Type::String),
        Expr::Bool(_) => Ok(Type::Bool),
        Expr::Null => Ok(Type::Null),
        Expr::Variable(name) => environment.get(name).or_else(|_| {
            functions.get(name).map(|function| Type::Function(
                function.params.iter().map(|parameter| parameter.annotation.as_ref().map(Type::from_name).unwrap_or(Type::Any)).collect(),
                Box::new(function.return_type.as_ref().map(Type::from_name).or_else(|| inferred_returns.get(name).cloned()).unwrap_or(Type::Unknown)),
            )).ok_or_else(|| format!("undefined variable '{name}'"))
        }),
        Expr::Array(items) => {
            let mut item_type = Type::Any;
            for (index, item) in items.iter().enumerate() {
                let next_type = infer(item, environment, functions, inferred_returns)?;
                item_type = if index == 0 {
                    next_type
                } else {
                    Type::join(item_type, next_type)
                };
            }
            Ok(Type::Array(Box::new(item_type)))
        }
        Expr::Map(entries) => {
            let mut value_type = Type::Any;
            for (index, (key, value)) in entries.iter().enumerate() {
                let key_type = infer(key, environment, functions, inferred_returns)?;
                require_type(&key_type, &Type::String, "map key")?;
                let next_type = infer(value, environment, functions, inferred_returns)?;
                value_type = if index == 0 {
                    next_type
                } else {
                    Type::join(value_type, next_type)
                };
            }
            Ok(Type::Map(Box::new(value_type)))
        }
        Expr::Index(collection, index) => {
            let collection_type = infer(collection, environment, functions, inferred_returns)?;
            let index_type = infer(index, environment, functions, inferred_returns)?;
            match collection_type {
                Type::Array(item) => {
                    require_type(&index_type, &Type::Number, "array index")?;
                    Ok(*item)
                }
                Type::Map(value) => {
                    require_type(&index_type, &Type::String, "map key")?;
                    Ok(*value)
                }
                Type::Any => Ok(Type::Any),
                Type::Unknown => Ok(Type::Unknown),
                other => Err(format!(
                    "cannot index a value of type {}",
                    other.label()
                )),
            }
        }
        Expr::Unary(operator, value) => {
            let value_type = infer(value, environment, functions, inferred_returns)?;
            match operator {
                UnaryOp::Negate => {
                    if value_type == Type::Unknown { return Ok(Type::Unknown); }
                    require_type(&value_type, &Type::Number, "unary '-'")?;
                    Ok(Type::Number)
                }
                UnaryOp::Not => {
                    if value_type == Type::Unknown { return Ok(Type::Unknown); }
                    require_type(&value_type, &Type::Bool, "unary '!'")?;
                    Ok(Type::Bool)
                }
            }
        }
        Expr::Binary(left, operator, right) => {
            let left_type = infer(left, environment, functions, inferred_returns)?;
            let right_type = infer(right, environment, functions, inferred_returns)?;
            infer_binary(&left_type, operator, &right_type)
        }
        Expr::Call(name, arguments) => infer_call(name, arguments, environment, functions, inferred_returns),
        Expr::Lambda(parameters, body) => {
            let mut local = environment.clone();
            let parameter_types = parameters.iter().map(|parameter| {
                parameter.annotation.as_ref().map(Type::from_name).unwrap_or(Type::Any)
            }).collect::<Vec<_>>();
            for (parameter, ty) in parameters.iter().zip(parameter_types.iter()) {
                local.set_shadow(parameter.name.clone(), ty.clone());
            }
            let result = infer(body, &local, functions, inferred_returns)?;
            Ok(Type::Function(parameter_types, Box::new(result)))
        }
        Expr::Invoke(callee, arguments) => {
            let callee_type = infer(callee, environment, functions, inferred_returns)?;
            let argument_types = arguments.iter().map(|argument| infer(argument, environment, functions, inferred_returns)).collect::<Result<Vec<_>, _>>()?;
            match callee_type {
                Type::Function(parameters, result) => {
                    if parameters.len() != argument_types.len() {
                        return Err(format!("function value expects {} argument(s), got {}", parameters.len(), argument_types.len()));
                    }
                    for (index, (actual, expected)) in argument_types.iter().zip(parameters.iter()).enumerate() {
                        require_type(actual, expected, &format!("argument {} of function value", index + 1))?;
                    }
                    Ok(*result)
                }
                Type::Any | Type::Unknown => Ok(Type::Any),
                other => Err(format!("value of type {} is not callable", other.label())),
            }
        }
    }
}

fn infer_binary(left: &Type, operator: &BinaryOp, right: &Type) -> Result<Type, String> {
    use BinaryOp::*;
    match operator {
        Add => {
            if matches!(left, Type::Unknown) || matches!(right, Type::Unknown) {
                let other = if matches!(left, Type::Unknown) { right } else { left };
                if matches!(other, Type::Unknown | Type::Number | Type::String) {
                    return Ok(Type::Unknown);
                }
                return Err(format!("type error for '+': cannot combine {} and {}", left.label(), right.label()));
            }
            if left.accepts(&Type::Number) && right.accepts(&Type::Number) {
                if matches!(left, Type::Any) || matches!(right, Type::Any) { return Ok(Type::Any); }
                return Ok(Type::Number);
            }
            if left.accepts(&Type::String) && right.accepts(&Type::String) {
                if matches!(left, Type::Any) || matches!(right, Type::Any) { return Ok(Type::Any); }
                return Ok(Type::String);
            }
            Err(format!("type error for '+': cannot combine {} and {}", left.label(), right.label()))
        }
        Subtract | Multiply | Divide | Remainder => {
            if matches!(left, Type::Unknown) || matches!(right, Type::Unknown) { return Ok(Type::Unknown); }
            require_type(left, &Type::Number, "arithmetic operator")?;
            require_type(right, &Type::Number, "arithmetic operator")?;
            if matches!(left, Type::Any) || matches!(right, Type::Any) { Ok(Type::Any) } else { Ok(Type::Number) }
        }
        Less | LessEqual | Greater | GreaterEqual => {
            if matches!(left, Type::Unknown) || matches!(right, Type::Unknown) {
                let other = if matches!(left, Type::Unknown) { right } else { left };
                if matches!(other, Type::Unknown | Type::Number | Type::String) { return Ok(Type::Bool); }
                return Err(format!("type error for comparison: incompatible types {} and {}", left.label(), right.label()));
            }
            let compatible = (left.accepts(&Type::Number) && right.accepts(&Type::Number))
                || (left.accepts(&Type::String) && right.accepts(&Type::String));
            if !compatible {
                return Err(format!("type error for comparison: incompatible types {} and {}", left.label(), right.label()));
            }
            Ok(Type::Bool)
        }
        Equal | NotEqual => Ok(Type::Bool),
        And | Or => {
            require_type(left, &Type::Bool, "logical operator")?;
            require_type(right, &Type::Bool, "logical operator")?;
            Ok(Type::Bool)
        }
    }
}

fn infer_call(
    name: &str,
    arguments: &[Expr],
    environment: &Environment,
    functions: &HashMap<String, Function>,
    inferred_returns: &HashMap<String, Type>,
) -> Result<Type, String> {
    let argument_types = arguments.iter()
        .map(|argument| infer(argument, environment, functions, inferred_returns))
        .collect::<Result<Vec<_>, _>>()?;

    // User-defined functions shadow built-ins with the same name.
    if let Some(function) = functions.get(name) {
        if arguments.len() != function.params.len() {
            return Err(format!(
                "function '{name}' expects {} argument(s), got {}",
                function.params.len(),
                arguments.len()
            ));
        }
        for (index, parameter) in function.params.iter().enumerate() {
            if let Some(annotation) = &parameter.annotation {
                let expected = Type::from_name(annotation);
                require_type(
                    &argument_types[index],
                    &expected,
                    &format!("argument '{}' of function '{name}'", parameter.name),
                )?;
            }
        }
        return Ok(function.return_type.as_ref()
            .map(Type::from_name)
            .or_else(|| inferred_returns.get(name).cloned())
            .unwrap_or(Type::Unknown));
    }

    // Function-valued variables can be invoked with the same concise syntax
    // as named functions: transform(value).
    if let Some(value_type) = environment.variables.get(name) {
        match value_type {
            Type::Function(parameters, result) => {
                if parameters.len() != argument_types.len() {
                    return Err(format!("function value '{name}' expects {} argument(s), got {}", parameters.len(), argument_types.len()));
                }
                for (index, (actual, expected)) in argument_types.iter().zip(parameters.iter()).enumerate() {
                    require_type(actual, expected, &format!("argument {} of function value '{name}'", index + 1))?;
                }
                return Ok((**result).clone());
            }
            other => return Err(format!("value '{name}' of type {} is not callable", other.label())),
        }
    }

    // Higher-order collection helpers accept a function value as a callback.
    let callback_kind = match name {
        "map" | "mapear" => Some(("map", 2)),
        "filter" | "filtrar" => Some(("filter", 2)),
        "each" | "for_each" | "para_cada" => Some(("each", 2)),
        "reduce" | "reducir" => Some(("reduce", 3)),
        _ => None,
    };
    if let Some((kind, arity)) = callback_kind {
        if argument_types.len() != arity {
            return Err(format!("{name}() expects {arity} argument(s), got {}", argument_types.len()));
        }
        let item_type = match &argument_types[0] {
            Type::Array(item) => (**item).clone(),
            Type::Any | Type::Unknown => Type::Any,
            other => return Err(format!("{name}() expects an array, found {}", other.label())),
        };
        let (callback_type, initial_type) = if kind == "reduce" {
            (&argument_types[2], Some(&argument_types[1]))
        } else {
            (&argument_types[1], None)
        };
        let (parameters, callback_result) = match callback_type {
            Type::Function(parameters, result) => (parameters, (**result).clone()),
            Type::Any | Type::Unknown => {
                return Ok(match kind {
                    "map" => Type::Array(Box::new(Type::Any)),
                    "filter" => argument_types[0].clone(),
                    "each" => Type::Null,
                    "reduce" => initial_type.cloned().unwrap_or(Type::Any),
                    _ => unreachable!(),
                });
            }
            other => return Err(format!("{name}() callback must be a function, found {}", other.label())),
        };
        let expected_arity = if kind == "reduce" { 2 } else { 1 };
        if parameters.len() != expected_arity {
            return Err(format!("{name}() callback expects {expected_arity} parameter(s), found {}", parameters.len()));
        }
        if kind == "reduce" {
            require_type(initial_type.unwrap(), &parameters[0], "reduce() initial value")?;
            require_type(&item_type, &parameters[1], "reduce() item")?;
        } else {
            require_type(&item_type, &parameters[0], &format!("{name}() callback item"))?;
        }
        if kind == "filter" {
            require_type(&callback_result, &Type::Bool, "filter() callback result")?;
        }
        return Ok(match kind {
            "map" => Type::Array(Box::new(callback_result)),
            "filter" => argument_types[0].clone(),
            "each" => Type::Null,
            "reduce" => callback_result,
            _ => unreachable!(),
        });
    }

    let (minimum, maximum, result) = match name {
        "page" => (2, 2, Type::String),
        "text" | "h1" | "h2" | "h3" | "h4" | "h5" | "h6" | "p" | "span" |
        "strong" | "em" | "code" | "li" | "button" | "small" | "label" | "style" |
        "div" | "main" | "section" | "header" | "footer" | "ul" | "ol" | "nav" |
        "article" | "aside" | "figure" | "figcaption" | "blockquote" | "pre" |
        "stylesheet" | "script" => (1, 1, Type::String),
        "a" | "img" => (2, 2, Type::String),
        "classed" => (3, 3, Type::String),
        "br" => (0, 0, Type::String),
                "upper" | "uppercase" | "mayusculas" | "lower" | "lowercase" | "minusculas" |
        "trim" | "recortar" => (1, 1, Type::String),
        "split" | "separar_texto" => (2, 2, Type::Array(Box::new(Type::String))),
        "replace" | "reemplazar" => (3, 3, Type::String),
        "starts_with" | "empieza_con" | "ends_with" | "termina_con" => (2, 2, Type::Bool),
        "json_parse" | "parse_json" | "analizar_json" => (1, 1, Type::Any),
        "json_stringify" | "to_json" | "a_json" | "json_pretty" | "json_bonito" => (1, 1, Type::String),
        "abs" | "absoluto" | "floor" | "piso" | "ceil" | "techo" | "round" | "redondear" | "sqrt" | "raiz" => (1, 1, Type::Number),
        "min" | "minimo" | "max" | "maximo" | "pow" | "potencia" => (2, 2, Type::Number),
        "clamp" | "limitar" => (3, 3, Type::Number),
                "range" => (1, 3, Type::Array(Box::new(Type::Number))),
        "read_text" | "leer_texto" => (1, 1, Type::String),
        "write_text" | "escribir_texto" | "append_text" | "anexar_texto" => (2, 2, Type::Bool),
        "file_exists" | "existe_archivo" | "create_dir" | "crear_carpeta" | "delete_file" | "eliminar_archivo" => (1, 1, Type::Bool),
        "list_dir" | "listar_carpeta" => (0, 1, Type::Array(Box::new(Type::String))),
        "args" | "argumentos" => (0, 0, Type::Array(Box::new(Type::String))),
        "argc" | "cantidad_argumentos" => (0, 0, Type::Number),
        "arg" | "argumento" => (1, 1, Type::Any),
        "len" | "keys" | "values" | "type" => (1, 1, Type::Any),
        "reverse" | "invertir" | "sort" | "ordenar" | "sum" | "suma" | "average" | "promedio" | "unique" | "unicos" => (1, 1, Type::Any),
        "slice" | "subarreglo" => (2, 3, Type::Any),
        "append" | "contains" | "remove" | "join" => (2, 2, Type::Any),
        "get" => (2, 3, Type::Any),
        "set" => (3, 3, Type::Any),
        _ => {
            let function = functions.get(name)
                .ok_or_else(|| format!("undefined function '{name}'"))?;
            if arguments.len() != function.params.len() {
                return Err(format!(
                    "function '{name}' expects {} argument(s), got {}",
                    function.params.len(),
                    arguments.len()
                ));
            }
            for (index, parameter) in function.params.iter().enumerate() {
                if let Some(annotation) = &parameter.annotation {
                    let expected = Type::from_name(annotation);
                    require_type(
                        &argument_types[index],
                        &expected,
                        &format!("argument '{}' of function '{name}'", parameter.name),
                    )?;
                }
            }
            return Ok(function.return_type.as_ref()
                .map(Type::from_name)
                .or_else(|| inferred_returns.get(name).cloned())
                .unwrap_or(Type::Unknown));
        }
    };

    if arguments.len() < minimum || arguments.len() > maximum {
        let expected = if minimum == maximum {
            minimum.to_string()
        } else {
            format!("{minimum} to {maximum}")
        };
        return Err(format!("'{name}' expects {expected} argument(s), got {}", arguments.len()));
    }

    match name {
        "read_text" | "leer_texto" | "file_exists" | "existe_archivo" | "create_dir" | "crear_carpeta" | "delete_file" | "eliminar_archivo" => {
            require_type(&argument_types[0], &Type::String, "file path")?;
        }
        "write_text" | "escribir_texto" | "append_text" | "anexar_texto" => {
            require_type(&argument_types[0], &Type::String, "file path")?;
            require_type(&argument_types[1], &Type::String, "file content")?;
        }
        "list_dir" | "listar_carpeta" => {
            if let Some(path) = argument_types.first() {
                require_type(path, &Type::String, "directory path")?;
            }
        }
        "arg" | "argumento" => {
            require_type(&argument_types[0], &Type::Number, "argument index")?;
        }
        "reverse" | "invertir" | "slice" | "subarreglo" => {
            match &argument_types[0] {
                Type::Array(_) | Type::String | Type::Any | Type::Unknown => {}
                other => return Err(format!("{name}() expects an array or string, found {}", other.label())),
            }
            for argument in argument_types.iter().skip(1) {
                require_type(argument, &Type::Number, &format!("{name}() index"))?;
            }
            return Ok(argument_types[0].clone());
        }
        "sort" | "ordenar" | "unique" | "unicos" => {
            match &argument_types[0] {
                Type::Array(item) => {
                    if matches!(name, "sort" | "ordenar") && !matches!(item.as_ref(), Type::Number | Type::String | Type::Any | Type::Unknown) {
                        return Err("sort() expects an array of numbers or strings".into());
                    }
                    return Ok(argument_types[0].clone());
                }
                Type::Any | Type::Unknown => return Ok(Type::Any),
                other => return Err(format!("{name}() expects an array, found {}", other.label())),
            }
        }
        "sum" | "suma" | "average" | "promedio" => {
            match &argument_types[0] {
                Type::Array(item) if matches!(item.as_ref(), Type::Number | Type::Any | Type::Unknown) => {}
                Type::Array(_) => return Err(format!("{name}() expects an array of numbers")),
                Type::Any | Type::Unknown => {}
                other => return Err(format!("{name}() expects an array, found {}", other.label())),
            }
            return Ok(Type::Number);
        }
        "range" => {
            for argument in &argument_types {
                require_type(argument, &Type::Number, "range() argument")?;
            }
        }
        "json_parse" | "parse_json" | "analizar_json" => {
            require_type(&argument_types[0], &Type::String, "json_parse() input")?;
            return Ok(Type::Any);
        }
        "json_stringify" | "to_json" | "a_json" | "json_pretty" | "json_bonito" => {
            return Ok(Type::String);
        }
        "abs" | "absoluto" | "floor" | "piso" | "ceil" | "techo" | "round" | "redondear" | "sqrt" | "raiz" |
        "min" | "minimo" | "max" | "maximo" | "pow" | "potencia" | "clamp" | "limitar" => {
            for argument in &argument_types {
                require_type(argument, &Type::Number, &format!("math helper argument for '{name}'"))?;
            }
            return Ok(Type::Number);
        }
        "upper" | "uppercase" | "mayusculas" | "lower" | "lowercase" | "minusculas" |
        "trim" | "recortar" | "split" | "separar_texto" | "replace" | "reemplazar" |
        "starts_with" | "empieza_con" | "ends_with" | "termina_con" => {
            for argument in &argument_types {
                require_type(argument, &Type::String, &format!("'{name}' argument"))?;
            }
        }
        "page" => {
            require_type(&argument_types[0], &Type::String, "page title")?;
            require_type(&argument_types[1], &Type::String, "page content")?;
        }
        "text" | "h1" | "h2" | "h3" | "h4" | "h5" | "h6" | "p" | "span" |
        "strong" | "em" | "code" | "li" | "button" | "small" | "label" | "style" |
        "div" | "main" | "section" | "header" | "footer" | "ul" | "ol" | "nav" |
        "article" | "aside" | "figure" | "figcaption" | "blockquote" | "pre" |
        "stylesheet" | "script" => {
            for argument in &argument_types {
                require_type(argument, &Type::String, &format!("'{name}' argument"))?;
            }
        }
        "a" | "img" => {
            for argument in &argument_types {
                require_type(argument, &Type::String, &format!("'{name}' argument"))?;
            }
        }
        "classed" => {
            for argument in &argument_types {
                require_type(argument, &Type::String, "classed argument")?;
            }
        }
        "len" => {
            if !matches!(&argument_types[0], Type::String | Type::Array(_) | Type::Map(_) | Type::Any | Type::Unknown) {
                return Err(format!("len() cannot accept {}", argument_types[0].label()));
            }
            return Ok(Type::Number);
        }
        "append" => {
            let Type::Array(item_type) = &argument_types[0] else {
                if matches!(&argument_types[0], Type::Any) { return Ok(Type::Any); }
                if matches!(&argument_types[0], Type::Unknown) { return Ok(Type::Unknown); }
                return Err(format!("append() expects an array, found {}", argument_types[0].label()));
            };
            return Ok(Type::Array(Box::new(Type::join((**item_type).clone(), argument_types[1].clone()))));
        }
        "keys" => {
            if matches!(&argument_types[0], Type::Unknown) { return Ok(Type::Unknown); }
            if !matches!(&argument_types[0], Type::Map(_) | Type::Any) {
                return Err(format!("keys() expects a map, found {}", argument_types[0].label()));
            }
            return Ok(Type::Array(Box::new(Type::String)));
        }
        "values" => {
            if matches!(&argument_types[0], Type::Unknown) { return Ok(Type::Unknown); }
            if let Type::Map(value) = &argument_types[0] {
                return Ok(Type::Array(value.clone()));
            }
            if matches!(&argument_types[0], Type::Any) { return Ok(Type::Array(Box::new(Type::Any))); }
            return Err(format!("values() expects a map, found {}", argument_types[0].label()));
        }
        "contains" => {
            match &argument_types[0] {
                Type::Array(_) | Type::Any | Type::Unknown => {}
                Type::Map(_) | Type::String => {
                    require_type(&argument_types[1], &Type::String, "contains() search value")?;
                }
                other => return Err(format!("contains() cannot search {}", other.label())),
            }
            return Ok(Type::Bool);
        }
        "get" => {
            let found = match &argument_types[0] {
                Type::Array(item) => {
                    require_type(&argument_types[1], &Type::Number, "get() array index")?;
                    (**item).clone()
                }
                Type::Map(value) => {
                    require_type(&argument_types[1], &Type::String, "get() map key")?;
                    (**value).clone()
                }
                Type::Any => Type::Any,
                Type::Unknown => Type::Unknown,
                other => return Err(format!("get() expects an array or map, found {}", other.label())),
            };
            return Ok(if let Some(fallback) = argument_types.get(2) {
                Type::join(found, fallback.clone())
            } else {
                Type::join(found, Type::Null)
            });
        }
        "set" => {
            return match (&argument_types[0], &argument_types[1]) {
                (Type::Array(item), Type::Number) => {
                    require_type(&argument_types[2], item, "set() array item")?;
                    Ok(Type::Array(item.clone()))
                }
                (Type::Map(value), Type::String) => {
                    require_type(&argument_types[2], value, "set() map value")?;
                    Ok(Type::Map(value.clone()))
                }
                (Type::Array(_), _) => Err("set() array index must be a number".into()),
                (Type::Map(_), _) => Err("set() map key must be a string".into()),
                (Type::Any, _) => Ok(Type::Any),
                (Type::Unknown, _) => Ok(Type::Unknown),
                (other, _) => Err(format!("set() expects an array or map, found {}", other.label())),
            };
        }
        "remove" => {
            match (&argument_types[0], &argument_types[1]) {
                (Type::Array(_), Type::Number) | (Type::Map(_), Type::String) => return Ok(argument_types[0].clone()),
                (Type::Any, _) => return Ok(Type::Any),
                (Type::Unknown, _) => return Ok(Type::Unknown),
                (other, _) => return Err(format!("remove() expects an array or map, found {}", other.label())),
            }
        }
        "join" => {
            let Type::Array(item) = &argument_types[0] else {
                if matches!(argument_types[0], Type::Unknown) { return Ok(Type::Unknown); }
                if matches!(argument_types[0], Type::Any) { return Ok(Type::String); }
                return Err(format!("join() expects an array, found {}", argument_types[0].label()));
            };
            require_type(item, &Type::String, "join() array item")?;
            require_type(&argument_types[1], &Type::String, "join() separator")?;
            return Ok(Type::String);
        }
        "type" => return Ok(Type::String),
        _ => {}
    }

    Ok(result)
}

#[cfg(test)]
mod tests {
    use super::check;
    use crate::{lexer, parser};

    fn check_source(source: &str) -> Result<(), String> {
        check(&parser::parse(lexer::lex(source)? )?)
    }

    #[test]
    fn type_checks_lambdas_function_references_and_callbacks() {
        assert!(check_source(r#"
fn double(value: number) -> number {
    return value * 2
}
triple = fn (value: number) => value * 3
numbers = [1, 2, 3]
let doubled: array<number> = map(numbers, double)
let tripled: array<number> = map(numbers, triple)
let filtered: array<number> = filter(numbers, fn (value) => value > 1)
let total: number = reduce(numbers, 0, fn (acc, value) => acc + value)
triple(4)
"#).is_ok());
        assert!(check_source("let values = map([1], 42)").unwrap_err().contains("callback must be a function"));
        assert!(check_source("let values = filter([1], fn (value) => \"invalid\")").unwrap_err().contains("filter() callback result"));
        assert!(check_source("let value = map([1], fn () => 2)").unwrap_err().contains("expects 1 parameter"));
    }

    #[test]
    fn infers_file_and_argument_builtin_types() {
        assert!(check_source(r#"
let contents: string = read_text("data.txt")
let saved: boolean = write_text("copy.txt", contents)
let appended: boolean = append_text("copy.txt", "!")
let exists: boolean = file_exists("copy.txt")
let made: boolean = create_dir("output")
let files: array<string> = list_dir("output")
let removed: boolean = delete_file("copy.txt")
let parameters: array<string> = args()
let total: number = argc()
let first: any = arg(0)
"#).is_ok());
        assert!(check_source("print(read_text(42))").unwrap_err().contains("file path"));
        assert!(check_source(r#"print(write_text("a", 2))"#).unwrap_err().contains("file content"));
        assert!(check_source(r#"print(arg("first"))"#).unwrap_err().contains("argument index"));
    }

    #[test]
    fn user_functions_can_shadow_builtin_names() {
        assert!(check_source(r#"
fn sum(left: number, right: number) -> number {
    return left + right
}
let total: number = sum(20, 22)
"#).is_ok());
    }

    #[test]
    fn checks_throw_values_inside_and_outside_try_blocks() {
        assert!(check_source(r#"
try {
    throw "failure"
} catch error {
    let message: string = error
}
throw 42
"#).is_ok());
    }

    #[test]
    fn checks_try_catch_error_scope_and_return_types() {
        assert!(check_source(r#"
fn load_name() -> string {
    try {
        return read_text("name.txt")
    } catch error {
        return "guest"
    }
}
let name: string = load_name()
try {
    print(read_text("data.txt"))
} catch problem {
    let message: string = problem
}
"#).is_ok());
        assert!(check_source(r#"
try {
    print(read_text("data.txt"))
} catch problem {
    let wrong: number = problem
}
"#).unwrap_err().contains("declaration of 'wrong'"));
    }
    #[test]
    fn infers_collection_transformations_and_numeric_reductions() {
        assert!(check_source(r#"
let values: array<number> = reverse([1, 2, 3])
let middle: array<number> = slice(values, 1, 2)
let sorted: array<number> = sort(values)
let distinct: array<number> = unique(values)
let total: number = sum(values)
let mean: number = average(values)
let letters: string = reverse("CS")
"#).is_ok());
        assert!(check_source("print(sort(42))").unwrap_err().contains("expects an array"));
        assert!(check_source(r#"print(sum(["one"]))"#).unwrap_err().contains("expects an array of numbers"));
        assert!(check_source("print(slice(42, 0))").unwrap_err().contains("expects an array or string"));
    }

    #[test]
    fn infers_range_as_an_array_of_numbers_and_checks_arity() {
        assert!(check_source(r#"
let numbers: array<number> = range(5)
for value in range(2, 8, 2) {
    print(value)
}
"#).is_ok());
        assert!(check_source("print(range())").unwrap_err().contains("expects 1 to 3"));
        assert!(check_source("print(range(\"one\"))").unwrap_err().contains("range() argument"));
    }
    #[test]
    fn validates_break_and_continue_only_inside_loops() {
        assert!(check_source(r#"
for value in [1, 2] {
    if value == 1 {
        continue
    }
    break
}
"#).is_ok());
        assert!(check_source("break").unwrap_err().contains("only be used inside a loop"));
        assert!(check_source("continuar").unwrap_err().contains("only be used inside a loop"));
        assert!(check_source(r#"fn invalid() {
    break
}"#).unwrap_err().contains("only be used inside a loop"));
    }
    #[test]
    fn infers_math_helper_types_and_validates_numeric_arguments() {
        assert!(check_source(r#"
let rounded: number = round(2.7)
let root: number = sqrt(9)
let bounded: number = clamp(15, 0, 10)
let bigger: number = max(rounded, root)
"#).is_ok());
        assert!(check_source("print(sqrt(\"nine\"))").unwrap_err().contains("sqrt"));
        assert!(check_source("print(clamp(1, 0))").unwrap_err().contains("expects 3"));
    }
    #[test]
    fn infers_json_helper_types_and_validates_input() {
        assert!(check_source(r#"
let raw: string = json_stringify({"name": "CS"})
let data: any = json_parse(raw)
let pretty: string = json_pretty(data)
"#).is_ok());
        assert!(check_source("print(json_parse(42))").unwrap_err().contains("json_parse() input"));
    }
    #[test]
    fn infers_string_helper_types_and_validates_arguments() {
        assert!(check_source(r#"
let title: string = upper(trim("  CS  "))
let parts: array<string> = split("one,two", ",")
let replaced: string = replace("hello world", "world", "CS")
let valid: boolean = starts_with(title, "CS")
let also_valid: boolean = ends_with(title, "CS")
"#).is_ok());
        assert!(check_source("print(upper(42))").unwrap_err().contains("upper"));
        assert!(check_source(r#"print(split("a,b", 2))"#).unwrap_err().contains("split"));
        assert!(check_source(r#"let parts: array<number> = split("a,b", ",")"#).unwrap_err().contains("declaration of 'parts'"));
    }
    #[test]
    fn accepts_decimal_literals_and_mixed_numeric_expressions() {
        assert!(check_source(r#"
let price: number = 19.99
let total: number = price + 2
let half: number = total / 2
if half > 10.0 {
    print("valid")
}
"#).is_ok());
    }

    #[test]
    fn infers_scalar_array_and_map_types() {
        assert!(check_source(r#"
name = "CS"
items = [1, 2, 3]
profile = {"name": "Ada", "active": true}
print(name)
print(items[0] + 1)
print(profile["name"])
"#).is_ok());
    }

    #[test]
    fn rejects_known_scalar_type_mismatches() {
        assert!(check_source(r#"print(1 + "two")"#).unwrap_err().contains("cannot combine number and string"));
        assert!(check_source("if 42 {\n print(\"no\")\n}").unwrap_err().contains("if condition"));
        assert!(check_source("print(len(true))").unwrap_err().contains("len() cannot accept boolean"));
    }

    #[test]
    fn checks_collection_index_types_and_loop_sources() {
        assert!(check_source(r#"items = [1, 2]
print(items["zero"])"#).unwrap_err().contains("array index"));
        assert!(check_source("for value in true {\n print(value)\n}").unwrap_err().contains("for expects"));
        assert!(check_source(r#"profile = {"name": "Ada"}
print(profile[0])"#).unwrap_err().contains("map key"));
    }

    #[test]
    fn type_checks_finally_blocks_and_returning_cleanup() {
        assert!(check_source(r#"
let status: string = "start"
try {
    status = "running"
} catch error {
    status = error
} finally {
    status = "finished"
}
print(status)
fn compute() -> number {
    try {
        return 1
    } catch error {
        return 2
    } finally {
        return 3
    }
}
print(compute())
"#).is_ok());
        assert!(check_source(r#"
try {
    print("work")
} catch error {
    print(error)
} finally {
    print(1 + "bad")
}
"#).unwrap_err().contains("cannot combine number and string"));
    }

    #[test]
    fn validates_builtin_and_user_function_arguments() {
        assert!(check_source("print(h1(42))").unwrap_err().contains("h1"));
        assert!(check_source("fn greet(name) {\n return name\n}\nprint(greet())").unwrap_err().contains("expects 1 argument"));
    }

    #[test]
    fn permits_unknown_function_parameter_types_and_dynamic_assignments() {
        assert!(check_source(r#"
fn card(title) {
    return h2(title)
}
value = 42
value = "now text"
print(card("Welcome"))
"#).is_ok());
    }

    #[test]
    fn checks_collection_iteration_and_html_builds() {
        assert!(check_source(r#"
items = [{"title": "one"}, {"title": "two"}]
for item in items {
    print(h2(item["title"]))
}
"#).is_ok());
        assert!(check_source(r#"print(page("CS", main(h1("Hello"))))"#).is_ok());
    }

    #[test]
    fn validates_typed_variables_and_function_signatures() {
        assert!(check_source(r#"
let age: number = 20
const name: string = "Ada"
let scores: array<number> = [10, 20, 30]
let profile: map<string, any> = {"name": name, "active": true}

fn add(a: number, b: number) -> number {
    return a + b
}

print(add(age, scores[0]))
print(profile["name"])
"#).is_ok());

        assert!(check_source(r#"let age: number = "twenty""#).unwrap_err().contains("declaration of 'age'"));
        assert!(check_source(r#"fn add(a: number) -> number {
    return "not a number"
}"#).unwrap_err().contains("function return"));
        assert!(check_source(r#"fn add(a: number) -> number {
    return a
}
print(add("wrong"))"#).unwrap_err().contains("argument 'a'"));
    }

    #[test]
    fn typed_collections_reject_wrong_item_updates_and_reassignments() {
        assert!(check_source(r#"let scores: array<number> = [1, 2]
scores[0] = "bad""#).unwrap_err().contains("array item assignment"));
        assert!(check_source(r#"let profile: map<string, number> = {"age": 20}
profile["age"] = "old""#).unwrap_err().contains("map value assignment"));
        assert!(check_source(r#"let active: boolean = true
active = 1"#).unwrap_err().contains("assignment to 'active'"));
    }


    #[test]
    fn generic_collection_types_reject_unknown_or_incompatible_items() {
        assert!(check_source(r#"let values: array<number> = [1]
values = append(values, "bad")"#).unwrap_err().contains("assignment to 'values'"));
        assert!(check_source(r#"let values: array<number> = [1]
values = set(values, 0, "bad")"#).unwrap_err().contains("set() array item"));
        assert!(check_source(r#"fn total(items: array<number>) -> number {
    return len(items)
}
unknown = [{"x": 1}, {"x": "text"}]
print(total(unknown[0]))"#).unwrap_err().contains("argument 'items'"));
    }


    #[test]
    fn infers_unannotated_function_return_types_and_calls() {
        assert!(check_source(r#"
fn twice(value: number) {
    return value * 2
}
fn greeting(name: string) {
    return make_message(name)
}
fn make_message(name: string) {
    return "Hello, " + name
}
let amount: number = twice(21)
let message: string = greeting("CS")
"#).is_ok());
    }

    #[test]
    fn infers_recursive_returns_from_concrete_base_cases() {
        assert!(check_source(r#"
fn count_down(value: number) {
    if value <= 0 {
        return 0
    } else {
        return count_down(value - 1)
    }
}
let result: number = count_down(5)
"#).is_ok());
    }

    #[test]
    fn joins_multiple_return_paths_and_accounts_for_fallthrough() {
        assert!(check_source(r#"
fn choose(flag: boolean) {
    if flag {
        return 42
    } else {
        return "forty-two"
    }
}
fn maybe(flag: boolean) {
    if flag {
        return 1
    }
}
let choice: any = choose(true)
let optional: any = maybe(false)
"#).is_ok());
    }

    #[test]
    fn validates_operations_after_function_return_inference() {
        let error = check_source(r#"
fn message() {
    return "hello"
}
fn broken() {
    return message() - 1
}
"#).unwrap_err();
        assert!(error.contains("arithmetic operator"), "{error}");
    }


    #[test]
    fn unresolved_recursive_types_do_not_leak_through_collections() {
        let error = check_source(r#"
fn loop_forever() {
    return loop_forever()
}
fn wrapped() {
    return [loop_forever()]
}
let numbers: array<number> = wrapped()
"#).unwrap_err();
        assert!(error.contains("declaration of 'numbers'"), "{error}");
    }

}
