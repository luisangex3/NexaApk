use std::collections::HashMap;

use crate::parser::{BinaryOp, Expr, Function, Program, Statement, UnaryOp};

const MAX_LOOP_ITERATIONS: i64 = 1_000_000;

#[derive(Debug, Clone, PartialEq)]
enum Value {
    Number(i64),
    String(String),
    Bool(bool),
    Null,
}

impl std::fmt::Display for Value {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Value::Number(value) => write!(f, "{value}"),
            Value::String(value) => write!(f, "{value}"),
            Value::Bool(value) => write!(f, "{value}"),
            Value::Null => write!(f, "null"),
        }
    }
}

#[derive(Clone)]
struct Binding {
    value: Value,
    constant: bool,
}

#[derive(Default)]
struct Environment {
    scopes: Vec<HashMap<String, Binding>>,
}

impl Environment {
    fn new() -> Self { Self { scopes: vec![HashMap::new()] } }
    fn push(&mut self) { self.scopes.push(HashMap::new()); }
    fn pop(&mut self) { if self.scopes.len() > 1 { self.scopes.pop(); } }

    fn define(&mut self, name: String, value: Value, constant: bool) -> Result<(), String> {
        let scope = self.scopes.last_mut().expect("environment always has a scope");
        if scope.contains_key(&name) {
            return Err(format!("'{name}' is already defined in this scope"));
        }
        scope.insert(name, Binding { value, constant });
        Ok(())
    }

    fn assign(&mut self, name: &str, value: Value) -> Result<(), String> {
        for scope in self.scopes.iter_mut().rev() {
            if let Some(binding) = scope.get_mut(name) {
                if binding.constant { return Err(format!("cannot change constant '{name}'")); }
                binding.value = value;
                return Ok(());
            }
        }
        self.define(name.to_owned(), value, false)
    }

    fn get(&self, name: &str) -> Result<Value, String> {
        self.scopes.iter().rev()
            .find_map(|scope| scope.get(name).map(|binding| binding.value.clone()))
            .ok_or_else(|| format!("undefined variable '{name}'"))
    }
}

enum Flow { Continue, Return(Value) }

pub fn run(program: &Program) -> Result<Vec<String>, String> {
    let mut runtime = Runtime {
        environment: Environment::new(),
        functions: HashMap::new(),
        output: Vec::new(),
    };
    runtime.execute(program)?;
    Ok(runtime.output)
}

struct Runtime {
    environment: Environment,
    functions: HashMap<String, Function>,
    output: Vec<String>,
}

impl Runtime {
    fn execute(&mut self, program: &Program) -> Result<(), String> {
        for statement in program {
            if let Statement::Function(function) = statement {
                if self.functions.insert(function.name.clone(), function.clone()).is_some() {
                    return Err(format!("function '{}' is already defined", function.name));
                }
            }
        }
        match self.execute_statements(program)? {
            Flow::Continue => Ok(()),
            Flow::Return(_) => Err("'return' can only be used inside a function".into()),
        }
    }

    fn execute_statements(&mut self, statements: &[Statement]) -> Result<Flow, String> {
        for statement in statements {
            match statement {
                Statement::Assign { name, value, constant } => {
                    let evaluated = self.evaluate(value)?;
                    if *constant {
                        self.environment.define(name.clone(), evaluated, true)?;
                    } else {
                        self.environment.assign(name, evaluated)?;
                    }
                }
                Statement::Print(value) => {
                    let output = self.evaluate(value)?.to_string();
                    self.output.push(output);
                }
                Statement::Function(_) => {}
                Statement::Return(value) => return Ok(Flow::Return(self.evaluate(value)?)),
                Statement::If { condition, then_body, else_body } => {
                    let body = match self.evaluate(condition)? {
                        Value::Bool(true) => then_body,
                        Value::Bool(false) => else_body,
                        _ => return Err("if condition must be true or false".into()),
                    };
                    if let Flow::Return(value) = self.execute_block(body)? {
                        return Ok(Flow::Return(value));
                    }
                }
                Statement::While { condition, body } => {
                    let mut iterations = 0;
                    loop {
                        match self.evaluate(condition)? {
                            Value::Bool(false) => break,
                            Value::Bool(true) => {}
                            _ => return Err("while condition must be true or false".into()),
                        }
                        iterations += 1;
                        if iterations > MAX_LOOP_ITERATIONS {
                            return Err("loop stopped after the safety limit of 1,000,000 iterations".into());
                        }
                        if let Flow::Return(value) = self.execute_block(body)? {
                            return Ok(Flow::Return(value));
                        }
                    }
                }
                Statement::For { name, end, body } => {
                    let end_value = match self.evaluate(end)? {
                        Value::Number(value) => value,
                        _ => return Err("for range must be an integer, for example: for i in 5 { ... }".into()),
                    };
                    if end_value < 0 { return Err("for range cannot be negative".into()); }
                    if end_value > MAX_LOOP_ITERATIONS {
                        return Err("for range exceeds the safety limit of 1,000,000 iterations".into());
                    }
                    self.environment.push();
                    let result: Result<Option<Value>, String> = (|| {
                        self.environment.define(name.clone(), Value::Number(0), false)?;
                        for index in 0..end_value {
                            self.environment.assign(name, Value::Number(index))?;
                            if let Flow::Return(value) = self.execute_block(body)? {
                                return Ok(Some(value));
                            }
                        }
                        Ok(None)
                    })();
                    self.environment.pop();
                    if let Some(value) = result? { return Ok(Flow::Return(value)); }
                }
                Statement::Expression(expr) => { self.evaluate(expr)?; }
            }
        }
        Ok(Flow::Continue)
    }

    fn execute_block(&mut self, statements: &[Statement]) -> Result<Flow, String> {
        self.environment.push();
        let result = self.execute_statements(statements);
        self.environment.pop();
        result
    }

    fn evaluate(&mut self, expr: &Expr) -> Result<Value, String> {
        match expr {
            Expr::Number(value) => Ok(Value::Number(*value)),
            Expr::String(value) => Ok(Value::String(value.clone())),
            Expr::Bool(value) => Ok(Value::Bool(*value)),
            Expr::Null => Ok(Value::Null),
            Expr::Variable(name) => self.environment.get(name),
            Expr::Call(name, args) => self.call(name, args),
            Expr::Unary(operator, value) => {
                let value = self.evaluate(value)?;
                match (operator, value) {
                    (UnaryOp::Negate, Value::Number(number)) =>
                        number.checked_neg().map(Value::Number).ok_or_else(|| "integer overflow".into()),
                    (UnaryOp::Not, Value::Bool(value)) => Ok(Value::Bool(!value)),
                    (UnaryOp::Negate, _) => Err("unary '-' requires an integer".into()),
                    (UnaryOp::Not, _) => Err("'!' requires a boolean".into()),
                }
            }
            Expr::Binary(left, BinaryOp::And, right) => {
                match self.evaluate(left)? {
                    Value::Bool(false) => Ok(Value::Bool(false)),
                    Value::Bool(true) => match self.evaluate(right)? {
                        Value::Bool(value) => Ok(Value::Bool(value)),
                        _ => Err("'&&' requires boolean values".into()),
                    },
                    _ => Err("'&&' requires boolean values".into()),
                }
            }
            Expr::Binary(left, BinaryOp::Or, right) => {
                match self.evaluate(left)? {
                    Value::Bool(true) => Ok(Value::Bool(true)),
                    Value::Bool(false) => match self.evaluate(right)? {
                        Value::Bool(value) => Ok(Value::Bool(value)),
                        _ => Err("'||' requires boolean values".into()),
                    },
                    _ => Err("'||' requires boolean values".into()),
                }
            }
            Expr::Binary(left, operator, right) => {
                let left = self.evaluate(left)?;
                let right = self.evaluate(right)?;
                Self::binary_operation(left, operator, right)
            }
        }
    }

    fn call(&mut self, name: &str, args: &[Expr]) -> Result<Value, String> {
        let function = self.functions.get(name).cloned()
            .ok_or_else(|| format!("undefined function '{name}'"))?;
        if args.len() != function.params.len() {
            return Err(format!("function '{name}' expects {} argument(s), got {}", function.params.len(), args.len()));
        }
        let mut values = Vec::with_capacity(args.len());
        for arg in args { values.push(self.evaluate(arg)?); }

        self.environment.push();
        let result = (|| {
            for (param, value) in function.params.iter().zip(values.into_iter()) {
                self.environment.define(param.clone(), value, false)?;
            }
            match self.execute_statements(&function.body)? {
                Flow::Continue => Ok(Value::Null),
                Flow::Return(value) => Ok(value),
            }
        })();
        self.environment.pop();
        result
    }

    fn binary_operation(left: Value, operator: &BinaryOp, right: Value) -> Result<Value, String> {
        use BinaryOp::*;
        match operator {
            Equal => Ok(Value::Bool(left == right)),
            NotEqual => Ok(Value::Bool(left != right)),
            Add => match (left, right) {
                (Value::Number(a), Value::Number(b)) =>
                    a.checked_add(b).map(Value::Number).ok_or_else(|| "integer overflow".into()),
                (Value::String(a), Value::String(b)) => Ok(Value::String(a + &b)),
                _ => Err("'+' requires two integers or two strings".into()),
            },
            Subtract | Multiply | Divide | Remainder => {
                let (a, b) = match (left, right) {
                    (Value::Number(a), Value::Number(b)) => (a, b),
                    _ => return Err("arithmetic operators require integers".into()),
                };
                let result = match operator {
                    Subtract => a.checked_sub(b),
                    Multiply => a.checked_mul(b),
                    Divide => {
                        if b == 0 { return Err("division by zero".into()); }
                        a.checked_div(b)
                    }
                    Remainder => {
                        if b == 0 { return Err("remainder by zero".into()); }
                        a.checked_rem(b)
                    }
                    _ => unreachable!(),
                };
                result.map(Value::Number).ok_or_else(|| "integer overflow".into())
            }
            Less | LessEqual | Greater | GreaterEqual => {
                let ordering = match (left, right) {
                    (Value::Number(a), Value::Number(b)) => a.partial_cmp(&b),
                    (Value::String(a), Value::String(b)) => a.partial_cmp(&b),
                    _ => return Err("comparison requires two integers or two strings".into()),
                }.expect("comparison is defined for supported values");
                let result = match operator {
                    Less => ordering.is_lt(),
                    LessEqual => !ordering.is_gt(),
                    Greater => ordering.is_gt(),
                    GreaterEqual => !ordering.is_lt(),
                    _ => unreachable!(),
                };
                Ok(Value::Bool(result))
            }
            And | Or => unreachable!("logical operators are evaluated with short-circuiting"),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::run;
    use crate::{lexer, parser};

    fn execute(source: &str) -> Result<Vec<String>, String> {
        let tokens = lexer::lex(source)?;
        let program = parser::parse(tokens)?;
        run(&program)
    }

    #[test]
    fn functions_conditions_and_loops_work() {
        let source = r#"
fn sum(a, b) {
    return a + b
}

total = sum(20, 22)
if total == 42 {
    print("CS works")
} else {
    print("wrong")
}

count = 0
while count < 2 {
    print(count)
    count = count + 1
}

for i in 2 {
    print(i)
}
"#;
        assert_eq!(execute(source).unwrap(), vec!["CS works", "0", "1", "0", "1"]);
    }

    #[test]
    fn constants_cannot_be_changed() {
        let result = execute("const answer = 42\nanswer = 5\n");
        assert_eq!(result.unwrap_err(), "cannot change constant 'answer'");
    }

    #[test]
    fn division_by_zero_is_an_error() {
        let result = execute("print(10 / 0)\n");
        assert_eq!(result.unwrap_err(), "division by zero");
    }
}
