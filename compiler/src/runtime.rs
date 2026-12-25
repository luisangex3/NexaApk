use std::collections::HashMap;
use crate::parser::{Expr, Program, Statement};

#[derive(Debug, Clone)]
enum Value { Number(i64), String(String) }

impl std::fmt::Display for Value {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self { Value::Number(n) => write!(f, "{n}"), Value::String(s) => write!(f, "{s}") }
    }
}

pub fn execute(program: &Program) -> Result<(), String> {
    let mut variables: HashMap<String, Value> = HashMap::new();
    for statement in program {
        match statement {
            Statement::Assign(name, expr) => {
                let value = evaluate(expr, &variables)?;
                variables.insert(name.clone(), value);
            }
            Statement::Print(expr) => println!("{}", evaluate(expr, &variables)?),
        }
    }
    Ok(())
}

fn evaluate(expr: &Expr, variables: &HashMap<String, Value>) -> Result<Value, String> {
    match expr {
        Expr::Number(n) => Ok(Value::Number(*n)),
        Expr::String(s) => Ok(Value::String(s.clone())),
        Expr::Variable(name) => variables.get(name).cloned().ok_or_else(|| format!("undefined variable '{name}'")),
        Expr::Add(left, right) => {
            let a = evaluate(left, variables)?;
            let b = evaluate(right, variables)?;
            match (a, b) {
                (Value::Number(x), Value::Number(y)) => x.checked_add(y).map(Value::Number).ok_or_else(|| "integer overflow".into()),
                (Value::String(x), Value::String(y)) => Ok(Value::String(x + &y)),
                _ => Err("operator '+' requires two numbers or two strings".into()),
            }
        }
    }
}
