use std::{collections::{BTreeMap, HashMap}, fs, path::{Component, Path, PathBuf}, io::Write};

use crate::parser::{BinaryOp, Expr, Function, Program, Statement, UnaryOp};

const MAX_LOOP_ITERATIONS: i64 = 1_000_000;
const MAX_COLLECTION_ITEMS: usize = 1_000_000;
const MAX_CALLABLES: usize = 100_000;

#[derive(Debug, Clone, PartialEq)]
enum Value {
    Number(i64),
    Decimal(f64),
    String(String),
    Bool(bool),
    Null,
    Array(Vec<Value>),
    Map(BTreeMap<String, Value>),
    Function(u64),
}

impl std::fmt::Display for Value {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Value::Number(value) => write!(f, "{value}"),
            Value::Decimal(value) => write!(f, "{value}"),
            Value::String(value) => write!(f, "{value}"),
            Value::Bool(value) => write!(f, "{value}"),
            Value::Null => write!(f, "null"),
            Value::Function(_) => write!(f, "<function>"),
            Value::Array(values) => {
                write!(f, "[")?;
                for (index, value) in values.iter().enumerate() {
                    if index > 0 { write!(f, ", ")?; }
                    match value {
                        Value::String(text) => write!(f, "{:?}", text)?,
                        _ => write!(f, "{value}")?,
                    }
                }
                write!(f, "]")
            }
            Value::Map(values) => {
                write!(f, "{{")?;
                for (index, (key, value)) in values.iter().enumerate() {
                    if index > 0 { write!(f, ", ")?; }
                    write!(f, "{:?}: ", key)?;
                    match value {
                        Value::String(text) => write!(f, "{:?}", text)?,
                        _ => write!(f, "{value}")?,
                    }
                }
                write!(f, "}}")
            }
        }
    }
}

fn numeric_value(value: &Value) -> Option<f64> {
    match value {
        Value::Number(value) => Some(*value as f64),
        Value::Decimal(value) => Some(*value),
        _ => None,
    }
}

fn decimal_result(value: f64) -> Result<Value, String> {
    if value.is_finite() {
        Ok(Value::Decimal(value))
    } else {
        Err("decimal overflow".into())
    }
}

#[derive(Clone)]
struct Binding {
    value: Value,
    constant: bool,
}

#[derive(Default, Clone)]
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

    fn assign_index(&mut self, name: &str, index: Value, value: Value) -> Result<(), String> {
        for scope in self.scopes.iter_mut().rev() {
            if let Some(binding) = scope.get_mut(name) {
                if binding.constant { return Err(format!("cannot change constant '{name}'")); }
                return match (&mut binding.value, index) {
                    (Value::Array(items), Value::Number(index)) => {
                        let index = usize::try_from(index)
                            .map_err(|_| "array index cannot be negative".to_owned())?;
                        let slot = items.get_mut(index).ok_or_else(|| "array index out of bounds".to_owned())?;
                        *slot = value;
                        Ok(())
                    }
                    (Value::Map(items), Value::String(key)) => {
                        items.insert(key, value);
                        Ok(())
                    }
                    (Value::Array(_), _) => Err("array index must be an integer".into()),
                    (Value::Map(_), _) => Err("map index must be a string".into()),
                    _ => Err("indexed assignment requires an array or map".into()),
                };
            }
        }
        Err(format!("undefined variable '{name}'"))
    }

    fn get(&self, name: &str) -> Result<Value, String> {
        self.scopes.iter().rev()
            .find_map(|scope| scope.get(name).map(|binding| binding.value.clone()))
            .ok_or_else(|| format!("undefined variable '{name}'"))
    }
}

enum Flow { Continue, Break, LoopContinue, Return(Value) }

#[derive(Clone)]
enum CallableBody {
    Expression(Expr),
    Block(Vec<Statement>),
}

#[derive(Clone)]
struct Callable {
    params: Vec<crate::parser::Parameter>,
    body: CallableBody,
    captured: Environment,
}

pub fn run(program: &Program) -> Result<Vec<String>, String> {
    let workspace = std::env::current_dir()
        .map_err(|error| format!("cannot resolve current directory: {error}"))?;
    run_in_workspace(program, &workspace, &[])
}

pub fn run_in_workspace(program: &Program, workspace: &Path, arguments: &[String]) -> Result<Vec<String>, String> {
    let workspace = fs::canonicalize(workspace)
        .map_err(|error| format!("cannot resolve CS workspace: {error}"))?;
    if !workspace.is_dir() {
        return Err("CS workspace must be a directory".into());
    }
    let mut runtime = Runtime {
        environment: Environment::new(),
        functions: HashMap::new(),
        output: Vec::new(),
        workspace,
        arguments: arguments.to_vec(),
        callables: HashMap::new(),
        next_callable_id: 1,
    };
    runtime.execute(program)?;
    Ok(runtime.output)
}

pub fn build_web(program: &Program) -> Result<String, String> {
    crate::typecheck::check(program)?;
    let output = run(program)?;
    if output.len() != 1 {
        return Err(format!("web build expects exactly one print(page(...)), got {} outputs", output.len()));
    }
    let document = output.into_iter().next().unwrap_or_default();
    if !document.trim_start().to_ascii_lowercase().starts_with("<!doctype html>") {
        return Err("web build output must be a complete page created with page(title, content)".into());
    }
    Ok(document)
}

fn escape_html(input: &str) -> String {
    input.replace('&', "&amp;").replace('<', "&lt;").replace('>', "&gt;")
        .replace('"', "&quot;").replace('\'', "&#39;")
}

fn html_element(tag: &str, content: &str, escape_content: bool) -> String {
    let body = if escape_content { escape_html(content) } else { content.to_owned() };
    format!("<{tag}>{body}</{tag}>")
}

fn is_container_tag(tag: &str) -> bool {
    matches!(tag,
        "article" | "aside" | "blockquote" | "button" | "code" | "div" |
        "em" | "figcaption" | "figure" | "footer" | "h1" | "h2" | "h3" |
        "h4" | "h5" | "h6" | "header" | "label" | "li" | "main" | "nav" |
        "ol" | "p" | "pre" | "section" | "small" | "span" | "strong" | "ul"
    )
}

fn is_safe_url(url: &str) -> bool {
    let url = url.trim();
    if url.is_empty() || url.contains('\\') || url.chars().any(char::is_control) {
        return false;
    }
    let lower = url.to_ascii_lowercase();
    if lower.starts_with("https://") || lower.starts_with("http://") ||
        lower.starts_with("mailto:") || lower.starts_with("tel:") ||
        url.starts_with("//") || url.starts_with('/') ||
        url.starts_with("./") || url.starts_with("../") ||
        url.starts_with('#') || url.starts_with('?') {
        return true;
    }
    let first_segment = url.split(['/', '?', '#']).next().unwrap_or("");
    !first_segment.contains(':')
}

fn builtin(name: &str, args: Vec<Value>) -> Result<Option<Value>, String> {
    let expected = match name {
        "text" | "h1" | "h2" | "h3" | "h4" | "h5" | "h6" | "p" | "span" | "strong" | "em" | "code" | "li" | "button" | "small" | "label" | "style" => Some(1),
        "div" | "main" | "section" | "header" | "footer" | "ul" | "ol" | "nav" | "article" | "aside" | "figure" | "figcaption" | "blockquote" | "pre" => Some(1),
        "a" | "img" => Some(2),
        "stylesheet" | "script" => Some(1),
        "classed" => Some(3),
        "br" => Some(0),
        _ => None,
    };
    let Some(expected) = expected else { return Ok(None); };
    if args.len() != expected {
        return Err(format!("HTML helper '{name}' expects {expected} argument(s), got {}", args.len()));
    }
    let strings = args.into_iter().map(|value| match value {
        Value::String(value) => Ok(value),
        _ => Err(format!("HTML helper '{name}' accepts string arguments only")),
    }).collect::<Result<Vec<_>, _>>()?;
    let result = match name {
        "text" => escape_html(&strings[0]),
        "h1" | "h2" | "h3" | "h4" | "h5" | "h6" | "p" | "span" | "strong" | "em" | "code" | "li" | "button" | "small" | "label" =>
            html_element(name, &strings[0], true),
        "div" | "main" | "section" | "header" | "footer" | "ul" | "ol" | "nav" | "article" | "aside" | "figure" | "figcaption" | "blockquote" | "pre" =>
            html_element(name, &strings[0], false),
        "a" => {
            let href = strings[1].trim();
            if !is_safe_url(href) {
                return Err("unsafe URL scheme in link; use http(s), mailto, or a relative URL".into());
            }
            format!("<a href=\"{}\">{}</a>", escape_html(href), escape_html(&strings[0]))
        }
        "img" => {
            let src = strings[0].trim();
            if !is_safe_url(src) {
                return Err("unsafe URL scheme in image; use http(s) or a relative URL".into());
            }
            format!("<img src=\"{}\" alt=\"{}\" loading=\"lazy\" decoding=\"async\">",
                escape_html(src), escape_html(&strings[1]))
        }
        "stylesheet" => {
            let href = strings[0].trim();
            if !is_safe_url(href) {
                return Err("unsafe URL scheme in stylesheet; use http(s) or a relative URL".into());
            }
            format!("<link rel=\"stylesheet\" href=\"{}\">", escape_html(href))
        }
        "script" => {
            let src = strings[0].trim();
            if !is_safe_url(src) {
                return Err("unsafe URL scheme in script; use http(s) or a relative URL".into());
            }
            format!("<script src=\"{}\" defer></script>", escape_html(src))
        }
        "classed" => {
            let tag = strings[0].trim().to_ascii_lowercase();
            if !is_container_tag(&tag) {
                return Err(format!("unsupported HTML tag '{tag}' in classed"));
            }
            let class_name = strings[1].trim();
            if class_name.is_empty() || class_name.chars().any(char::is_control) {
                return Err("classed requires a non-empty CSS class without control characters".into());
            }
            format!("<{tag} class=\"{}\">{}</{tag}>", escape_html(class_name), strings[2])
        }
        "br" => "<br>".to_owned(),
        "style" => {
            let css = strings[0].replace("</style", "<\\/style");
            format!("<style>\n{css}\n</style>")
        }
        _ => unreachable!(),
    };
    Ok(Some(Value::String(result)))
}

fn collection_index(collection: &Value, index: &Value) -> Result<Option<Value>, String> {
    match (collection, index) {
        (Value::Array(items), Value::Number(index)) => {
            let index = usize::try_from(*index)
                .map_err(|_| "array index cannot be negative".to_owned())?;
            Ok(items.get(index).cloned())
        }
        (Value::Array(_), _) => Err("array index must be an integer".into()),
        (Value::Map(items), Value::String(key)) => Ok(items.get(key).cloned()),
        (Value::Map(_), _) => Err("map index must be a string".into()),
        _ => Err("indexing requires an array with an integer or a map with a string".into()),
    }
}

fn to_json_value(value: &Value) -> Result<serde_json::Value, String> {
    use serde_json::{Map, Number, Value as JsonValue};

    match value {
        Value::Number(number) => Ok(JsonValue::Number(Number::from(*number))),
        Value::Decimal(number) => Number::from_f64(*number)
            .map(JsonValue::Number)
            .ok_or_else(|| "cannot serialize a non-finite decimal to JSON".into()),
        Value::String(text) => Ok(JsonValue::String(text.clone())),
        Value::Bool(value) => Ok(JsonValue::Bool(*value)),
        Value::Null => Ok(JsonValue::Null),
        Value::Array(items) => {
            if items.len() > MAX_COLLECTION_ITEMS {
                return Err("array exceeds the JSON safety limit of 1,000,000 items".into());
            }
            items.iter().map(to_json_value).collect::<Result<Vec<_>, _>>()
                .map(JsonValue::Array)
        }
        Value::Map(items) => {
            if items.len() > MAX_COLLECTION_ITEMS {
                return Err("object exceeds the JSON safety limit of 1,000,000 items".into());
            }
            let mut object = Map::new();
            for (key, value) in items {
                object.insert(key.clone(), to_json_value(value)?);
            }
            Ok(JsonValue::Object(object))
        }
        Value::Function(_) => Err("function values cannot be serialized to JSON".into()),
    }
}

fn from_json_value(value: serde_json::Value) -> Result<Value, String> {
    use serde_json::Value as JsonValue;

    match value {
        JsonValue::Null => Ok(Value::Null),
        JsonValue::Bool(value) => Ok(Value::Bool(value)),
        JsonValue::String(value) => Ok(Value::String(value)),
        JsonValue::Number(value) => {
            if let Some(integer) = value.as_i64() {
                Ok(Value::Number(integer))
            } else if let Some(decimal) = value.as_f64() {
                decimal_result(decimal)
            } else {
                Err("JSON number is outside the supported numeric range".into())
            }
        }
        JsonValue::Array(items) => {
            if items.len() > MAX_COLLECTION_ITEMS {
                return Err("JSON array exceeds the safety limit of 1,000,000 items".into());
            }
            items.into_iter().map(from_json_value).collect::<Result<Vec<_>, _>>()
                .map(Value::Array)
        }
        JsonValue::Object(items) => {
            if items.len() > MAX_COLLECTION_ITEMS {
                return Err("JSON object exceeds the safety limit of 1,000,000 items".into());
            }
            items.into_iter()
                .map(|(key, value)| Ok((key, from_json_value(value)?)))
                .collect::<Result<BTreeMap<_, _>, String>>()
                .map(Value::Map)
        }
    }
}

fn math_builtin(name: &str, args: &[Value]) -> Result<Option<Value>, String> {
    let canonical = match name {
        "abs" | "absoluto" => "abs",
        "min" | "minimo" => "min",
        "max" | "maximo" => "max",
        "floor" | "piso" => "floor",
        "ceil" | "techo" => "ceil",
        "round" | "redondear" => "round",
        "sqrt" | "raiz" => "sqrt",
        "pow" | "potencia" => "pow",
        "clamp" | "limitar" => "clamp",
        _ => return Ok(None),
    };

    let expected = match canonical {
        "abs" | "floor" | "ceil" | "round" | "sqrt" => 1,
        "min" | "max" | "pow" => 2,
        "clamp" => 3,
        _ => unreachable!(),
    };
    if args.len() != expected {
        return Err(format!(
            "math helper '{name}' expects {expected} argument(s), got {}",
            args.len()
        ));
    }

    let number = |index: usize| -> Result<f64, String> {
        numeric_value(&args[index])
            .ok_or_else(|| format!("math helper '{name}' accepts numbers only"))
    };

    let result = match canonical {
        "abs" => match &args[0] {
            Value::Number(value) => Value::Number(
                value.checked_abs().ok_or_else(|| "integer overflow in abs()".to_owned())?
            ),
            Value::Decimal(value) => decimal_result(value.abs())?,
            _ => return Err(format!("math helper '{name}' accepts numbers only")),
        },
        "min" | "max" => {
            let left = number(0)?;
            let right = number(1)?;
            let choose_left = if canonical == "min" { left <= right } else { left >= right };
            args[if choose_left { 0 } else { 1 }].clone()
        }
        "floor" | "ceil" | "round" => match &args[0] {
            Value::Number(value) => Value::Number(*value),
            _ => {
                let value = number(0)?;
                let rounded = match canonical {
                    "floor" => value.floor(),
                    "ceil" => value.ceil(),
                    "round" => value.round(),
                    _ => unreachable!(),
                };
                if !rounded.is_finite() || rounded < i64::MIN as f64 || rounded >= i64::MAX as f64 {
                    return Err(format!("math helper '{name}' result is outside the integer range"));
                }
                Value::Number(rounded as i64)
            }
        },
        "sqrt" => {
            let value = number(0)?;
            if value < 0.0 {
                return Err("sqrt() cannot accept a negative number".into());
            }
            decimal_result(value.sqrt())?
        }
        "pow" => {
            let base = number(0)?;
            let exponent = number(1)?;
            decimal_result(base.powf(exponent))?
        }
        "clamp" => {
            let value = number(0)?;
            let minimum = number(1)?;
            let maximum = number(2)?;
            if minimum > maximum {
                return Err("clamp() minimum cannot be greater than maximum".into());
            }
            if value < minimum { args[1].clone() }
            else if value > maximum { args[2].clone() }
            else { args[0].clone() }
        }
        _ => unreachable!(),
    };

    Ok(Some(result))
}

fn json_builtin(name: &str, args: &[Value]) -> Result<Option<Value>, String> {
    let canonical = match name {
        "json_parse" | "parse_json" | "analizar_json" => "parse",
        "json_stringify" | "to_json" | "a_json" => "stringify",
        "json_pretty" | "json_bonito" => "pretty",
        _ => return Ok(None),
    };

    if args.len() != 1 {
        return Err(format!("JSON helper '{name}' expects 1 argument(s), got {}", args.len()));
    }

    let result = match canonical {
        "parse" => {
            let source = match &args[0] {
                Value::String(source) => source,
                _ => return Err("json_parse() expects a string".into()),
            };
            let parsed = serde_json::from_str::<serde_json::Value>(source)
                .map_err(|error| format!("json_parse() invalid JSON: {error}"))?;
            from_json_value(parsed)?
        }
        "stringify" | "pretty" => {
            let value = to_json_value(&args[0])?;
            let encoded = if canonical == "pretty" {
                serde_json::to_string_pretty(&value)
            } else {
                serde_json::to_string(&value)
            }.map_err(|error| format!("JSON serialization failed: {error}"))?;
            Value::String(encoded)
        }
        _ => unreachable!(),
    };

    Ok(Some(result))
}

fn string_builtin(name: &str, args: &[Value]) -> Result<Option<Value>, String> {
    let canonical = match name {
        "upper" | "uppercase" | "mayusculas" => "upper",
        "lower" | "lowercase" | "minusculas" => "lower",
        "trim" | "recortar" => "trim",
        "split" | "separar_texto" => "split",
        "replace" | "reemplazar" => "replace",
        "starts_with" | "empieza_con" => "starts_with",
        "ends_with" | "termina_con" => "ends_with",
        _ => return Ok(None),
    };

    let expected = match canonical {
        "upper" | "lower" | "trim" => 1,
        "split" | "starts_with" | "ends_with" => 2,
        "replace" => 3,
        _ => unreachable!(),
    };
    if args.len() != expected {
        return Err(format!(
            "string helper '{name}' expects {expected} argument(s), got {}",
            args.len()
        ));
    }

    let strings = args.iter().map(|value| match value {
        Value::String(value) => Ok(value.as_str()),
        _ => Err(format!("string helper '{name}' accepts string arguments only")),
    }).collect::<Result<Vec<_>, _>>()?;

    let value = match canonical {
        "upper" => Value::String(strings[0].to_uppercase()),
        "lower" => Value::String(strings[0].to_lowercase()),
        "trim" => Value::String(strings[0].trim().to_owned()),
        "split" => {
            if strings[1].is_empty() {
                return Err("split() separator cannot be empty".into());
            }
            let parts = strings[0].split(strings[1])
                .map(|part| Value::String(part.to_owned()))
                .collect::<Vec<_>>();
            if parts.len() > MAX_COLLECTION_ITEMS {
                return Err("split() result exceeds the safety limit of 1,000,000 items".into());
            }
            Value::Array(parts)
        }
        "replace" => {
            if strings[1].is_empty() {
                return Err("replace() search text cannot be empty".into());
            }
            Value::String(strings[0].replace(strings[1], strings[2]))
        }
        "starts_with" => Value::Bool(strings[0].starts_with(strings[1])),
        "ends_with" => Value::Bool(strings[0].ends_with(strings[1])),
        _ => unreachable!(),
    };
    Ok(Some(value))
}

fn collection_builtin(name: &str, args: &[Value]) -> Result<Option<Value>, String> {
    let Some(expected) = (match name {
        "len" | "keys" | "values" | "type" |
        "reverse" | "invertir" | "sort" | "ordenar" | "sum" | "suma" |
        "average" | "promedio" | "unique" | "unicos" => Some((1, 1)),
        "append" | "contains" | "remove" | "join" => Some((2, 2)),
        "slice" | "subarreglo" => Some((2, 3)),
        "range" => Some((1, 3)),
        "get" => Some((2, 3)),
        "set" => Some((3, 3)),
        _ => None,
    }) else { return Ok(None); };
    if args.len() < expected.0 || args.len() > expected.1 {
        let arity = if expected.0 == expected.1 {
            expected.0.to_string()
        } else if expected.1 == expected.0 + 1 {
            format!("{} or {}", expected.0, expected.1)
        } else {
            format!("{} to {}", expected.0, expected.1)
        };
        return Err(format!("built-in '{name}' expects {arity} argument(s), got {}", args.len()));
    }

    let value = match name {
        "len" => {
            let length = match &args[0] {
                Value::String(value) => value.chars().count(),
                Value::Array(value) => value.len(),
                Value::Map(value) => value.len(),
                _ => return Err("len() accepts a string, array, or map".into()),
            };
            Value::Number(i64::try_from(length).map_err(|_| "collection is too large".to_owned())?)
        }
        "reverse" | "invertir" => match &args[0] {
            Value::Array(items) => Value::Array(items.iter().cloned().rev().collect()),
            Value::String(text) => Value::String(text.chars().rev().collect()),
            _ => return Err("reverse() expects an array or string".into()),
        },
        "slice" | "subarreglo" => {
            let read_index = |index: usize| -> Result<i64, String> {
                match args.get(index) {
                    Some(Value::Number(value)) => Ok(*value),
                    _ => Err("slice() indexes must be integers".into()),
                }
            };
            let start = read_index(1)?;
            match &args[0] {
                Value::Array(items) => {
                    let start = slice_bound(start, items.len());
                    let end = args.get(2).map(|_| read_index(2)).transpose()?
                        .map(|value| slice_bound(value, items.len())).unwrap_or(items.len());
                    Value::Array(if end < start { Vec::new() } else { items[start..end].to_vec() })
                }
                Value::String(text) => {
                    let characters = text.chars().collect::<Vec<_>>();
                    let start = slice_bound(start, characters.len());
                    let end = args.get(2).map(|_| read_index(2)).transpose()?
                        .map(|value| slice_bound(value, characters.len())).unwrap_or(characters.len());
                    Value::String(if end < start { String::new() } else { characters[start..end].iter().collect() })
                }
                _ => return Err("slice() expects an array or string".into()),
            }
        }
        "sort" | "ordenar" => {
            let mut items = match &args[0] {
                Value::Array(items) => items.clone(),
                _ => return Err("sort() expects an array".into()),
            };
            let numeric = items.iter().all(|item| numeric_value(item).is_some());
            let textual = items.iter().all(|item| matches!(item, Value::String(_)));
            if numeric {
                items.sort_by(|left, right| numeric_value(left).unwrap().partial_cmp(&numeric_value(right).unwrap()).unwrap());
            } else if textual {
                items.sort_by(|left, right| match (left, right) {
                    (Value::String(a), Value::String(b)) => a.cmp(b),
                    _ => unreachable!(),
                });
            } else if !items.is_empty() {
                return Err("sort() accepts arrays containing only numbers or only strings".into());
            }
            Value::Array(items)
        }
        "sum" | "suma" => {
            let items = match &args[0] {
                Value::Array(items) => items,
                _ => return Err("sum() expects an array".into()),
            };
            let mut integer_total = 0_i64;
            let mut decimal_total = 0.0_f64;
            let mut has_decimal = false;
            for item in items {
                match item {
                    Value::Number(value) if !has_decimal => {
                        integer_total = integer_total.checked_add(*value)
                            .ok_or_else(|| "sum() integer overflow".to_owned())?;
                    }
                    Value::Number(value) => decimal_total += *value as f64,
                    Value::Decimal(value) => {
                        if !has_decimal {
                            decimal_total = integer_total as f64;
                            has_decimal = true;
                        }
                        decimal_total += *value;
                    }
                    _ => return Err("sum() accepts arrays containing only numbers".into()),
                }
            }
            if has_decimal { decimal_result(decimal_total)? } else { Value::Number(integer_total) }
        }
        "average" | "promedio" => {
            let items = match &args[0] {
                Value::Array(items) => items,
                _ => return Err("average() expects an array".into()),
            };
            if items.is_empty() {
                return Err("average() cannot calculate the average of an empty array".into());
            }
            let mut total = 0.0_f64;
            for item in items {
                total += numeric_value(item)
                    .ok_or_else(|| "average() accepts arrays containing only numbers".to_owned())?;
            }
            decimal_result(total / items.len() as f64)?
        }
        "unique" | "unicos" => {
            let items = match &args[0] {
                Value::Array(items) => items,
                _ => return Err("unique() expects an array".into()),
            };
            let mut seen = std::collections::HashSet::new();
            let mut unique = Vec::new();
            for item in items {
                let key = collection_value_key(item)?;
                if seen.insert(key) {
                    unique.push(item.clone());
                }
            }
            Value::Array(unique)
        }
        "range" => {
            let read_integer = |index: usize| -> Result<i64, String> {
                match args.get(index) {
                    Some(Value::Number(value)) => Ok(*value),
                    _ => Err("range() arguments must be integers".into()),
                }
            };
            let (start, stop, step) = match args.len() {
                1 => (0, read_integer(0)?, 1),
                2 => (read_integer(0)?, read_integer(1)?, 1),
                3 => (read_integer(0)?, read_integer(1)?, read_integer(2)?),
                _ => unreachable!(),
            };
            if step == 0 {
                return Err("range() step cannot be zero".into());
            }
            let mut items = Vec::new();
            let mut current = start;
            while if step > 0 { current < stop } else { current > stop } {
                if items.len() >= MAX_COLLECTION_ITEMS {
                    return Err("range() exceeds the safety limit of 1,000,000 items".into());
                }
                items.push(Value::Number(current));
                current = current.checked_add(step)
                    .ok_or_else(|| "range() integer overflow".to_owned())?;
            }
            Value::Array(items)
        }
        "append" => {
            let mut items = match &args[0] {
                Value::Array(items) => items.clone(),
                _ => return Err("append() expects an array as its first argument".into()),
            };
            if items.len() >= MAX_COLLECTION_ITEMS {
                return Err("array reached the safety limit of 1,000,000 items".into());
            }
            items.push(args[1].clone());
            Value::Array(items)
        }
        "keys" => match &args[0] {
            Value::Map(items) => Value::Array(items.keys().cloned().map(Value::String).collect()),
            _ => return Err("keys() expects a map".into()),
        },
        "values" => match &args[0] {
            Value::Map(items) => Value::Array(items.values().cloned().collect()),
            _ => return Err("values() expects a map".into()),
        },
        "contains" => match (&args[0], &args[1]) {
            (Value::Array(items), value) => Value::Bool(items.contains(value)),
            (Value::Map(items), Value::String(key)) => Value::Bool(items.contains_key(key)),
            (Value::String(text), Value::String(part)) => Value::Bool(text.contains(part)),
            (Value::Map(_), _) => return Err("contains() requires a string map key".into()),
            _ => return Err("contains() expects an array, map, or string".into()),
        },
        "get" => {
            let fallback = args.get(2).cloned().unwrap_or(Value::Null);
            collection_index(&args[0], &args[1])?.unwrap_or(fallback)
        }
        "set" => match (&args[0], &args[1]) {
            (Value::Array(items), Value::Number(index)) => {
                let index = usize::try_from(*index)
                    .map_err(|_| "array index cannot be negative".to_owned())?;
                let mut updated = items.clone();
                let slot = updated.get_mut(index).ok_or_else(|| "array index out of bounds".to_owned())?;
                *slot = args[2].clone();
                Value::Array(updated)
            }
            (Value::Array(_), _) => return Err("array index must be an integer".into()),
            (Value::Map(items), Value::String(key)) => {
                let mut updated = items.clone();
                updated.insert(key.clone(), args[2].clone());
                Value::Map(updated)
            }
            (Value::Map(_), _) => return Err("map index must be a string".into()),
            _ => return Err("set() expects an array or map as its first argument".into()),
        },
        "remove" => match (&args[0], &args[1]) {
            (Value::Array(items), Value::Number(index)) => {
                let index = usize::try_from(*index)
                    .map_err(|_| "array index cannot be negative".to_owned())?;
                let mut updated = items.clone();
                if index >= updated.len() { return Err("array index out of bounds".into()); }
                updated.remove(index);
                Value::Array(updated)
            }
            (Value::Array(_), _) => return Err("array index must be an integer".into()),
            (Value::Map(items), Value::String(key)) => {
                let mut updated = items.clone();
                if updated.remove(key).is_none() {
                    return Err(format!("map key '{key}' does not exist"));
                }
                Value::Map(updated)
            }
            (Value::Map(_), _) => return Err("map key must be a string".into()),
            _ => return Err("remove() expects an array or map as its first argument".into()),
        },
        "join" => {
            let items = match &args[0] {
                Value::Array(items) => items,
                _ => return Err("join() expects an array as its first argument".into()),
            };
            let separator = match &args[1] {
                Value::String(value) => value,
                _ => return Err("join() separator must be a string".into()),
            };
            let strings = items.iter().map(|item| match item {
                Value::String(value) => Ok(value.as_str()),
                _ => Err("join() only accepts arrays of strings".to_owned()),
            }).collect::<Result<Vec<_>, _>>()?;
            Value::String(strings.join(separator))
        }
        "type" => Value::String(match &args[0] {
            Value::Number(_) | Value::Decimal(_) => "number",
            Value::String(_) => "string",
            Value::Bool(_) => "boolean",
            Value::Null => "null",
            Value::Array(_) => "array",
            Value::Map(_) => "map",
            Value::Function(_) => "function",
        }.to_owned()),
        _ => unreachable!(),
    };
    Ok(Some(value))
}

fn collection_value_key(value: &Value) -> Result<String, String> {
    Ok(match value {
        Value::Number(number) => format!("number:{number}"),
        Value::Decimal(number) => format!("number:{}", if *number == 0.0 { "0".into() } else { number.to_string() }),
        Value::String(text) => format!("string:{}", serde_json::to_string(text).map_err(|error| error.to_string())?),
        Value::Bool(value) => format!("boolean:{value}"),
        Value::Null => "null".into(),
        Value::Array(items) => {
            let parts = items.iter().map(collection_value_key).collect::<Result<Vec<_>, _>>()?;
            let encoded = parts.iter().map(|part| format!("{}:{part}", part.len())).collect::<String>();
            format!("array:{}:{encoded}", parts.len())
        }
        Value::Map(items) => {
            let parts = items.iter().map(|(key, value)| {
                let key = serde_json::to_string(key).map_err(|error| error.to_string())?;
                let value = collection_value_key(value)?;
                Ok(format!("{}:{key}{}:{value}", key.len(), value.len()))
            }).collect::<Result<Vec<_>, String>>()?;
            let encoded = parts.concat();
            format!("map:{}:{encoded}", parts.len())
        }
        Value::Function(_) => return Err("function values cannot be used as collection keys".into()),
    })
}

fn slice_bound(value: i64, length: usize) -> usize {
    let length = length as i128;
    let value = value as i128;
    if value < 0 {
        (length + value).clamp(0, length) as usize
    } else {
        value.clamp(0, length) as usize
    }
}
const MAX_FILE_BYTES: u64 = 5 * 1024 * 1024;
const MAX_DIRECTORY_ENTRIES: usize = 10_000;

fn workspace_path(root: &Path, relative: &str) -> Result<PathBuf, String> {
    let input = Path::new(relative);
    if relative.trim().is_empty()
        || input.is_absolute()
        || input.components().any(|part| !matches!(part, Component::Normal(_)))
    {
        return Err("file paths must be safe relative paths inside the CS workspace".into());
    }

    let canonical_root = fs::canonicalize(root)
        .map_err(|error| format!("cannot resolve CS workspace: {error}"))?;
    let candidate = canonical_root.join(input);
    let parent = candidate.parent()
        .ok_or_else(|| "file path has no parent directory".to_owned())?;
    let canonical_parent = fs::canonicalize(parent)
        .map_err(|error| format!("cannot resolve file parent directory: {error}"))?;
    if !canonical_parent.starts_with(&canonical_root) {
        return Err("file access outside the CS workspace is not allowed".into());
    }

    let file_name = candidate.file_name()
        .ok_or_else(|| "file path must name a file".to_owned())?;
    let resolved = canonical_parent.join(file_name);
    match fs::symlink_metadata(&resolved) {
        Ok(metadata) => {
            if metadata.file_type().is_symlink() {
                return Err("symbolic links are not supported by CS file operations".into());
            }
            let canonical = fs::canonicalize(&resolved)
                .map_err(|error| format!("cannot resolve file path: {error}"))?;
            if !canonical.starts_with(&canonical_root) {
                return Err("file access outside the CS workspace is not allowed".into());
            }
            Ok(canonical)
        }
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(resolved),
        Err(error) => Err(format!("cannot inspect file path: {error}")),
    }
}

fn create_workspace_directory(root: &Path, relative: &str) -> Result<(), String> {
    let input = Path::new(relative);
    if relative.trim().is_empty()
        || input.is_absolute()
        || input.components().any(|part| !matches!(part, Component::Normal(_)))
    {
        return Err("directory paths must be safe relative paths inside the CS workspace".into());
    }

    let canonical_root = fs::canonicalize(root)
        .map_err(|error| format!("cannot resolve CS workspace: {error}"))?;
    let mut current = canonical_root.clone();
    for component in input.components() {
        let Component::Normal(name) = component else { unreachable!() };
        current.push(name);
        match fs::symlink_metadata(&current) {
            Ok(metadata) => {
                if metadata.file_type().is_symlink() || !metadata.is_dir() {
                    return Err("directory path contains a symbolic link or non-directory".into());
                }
                let canonical = fs::canonicalize(&current)
                    .map_err(|error| format!("cannot resolve directory: {error}"))?;
                if !canonical.starts_with(&canonical_root) {
                    return Err("directory access outside the CS workspace is not allowed".into());
                }
                current = canonical;
            }
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => {
                fs::create_dir(&current)
                    .map_err(|error| format!("cannot create directory: {error}"))?;
            }
            Err(error) => return Err(format!("cannot inspect directory: {error}")),
        }
    }
    Ok(())
}

fn file_builtin(
    workspace: &Path,
    name: &str,
    args: &[Value],
) -> Result<Option<Value>, String> {
    let canonical = match name {
        "read_text" | "leer_texto" => "read",
        "write_text" | "escribir_texto" => "write",
        "append_text" | "anexar_texto" => "append",
        "file_exists" | "existe_archivo" => "exists",
        "create_dir" | "crear_carpeta" => "mkdir",
        "list_dir" | "listar_carpeta" => "list",
        "delete_file" | "eliminar_archivo" => "delete",
        _ => return Ok(None),
    };

    let valid_arity = match canonical {
        "read" | "exists" | "mkdir" | "delete" => args.len() == 1,
        "write" | "append" => args.len() == 2,
        "list" => args.len() <= 1,
        _ => false,
    };
    if !valid_arity {
        let expected = match canonical {
            "read" | "exists" | "mkdir" | "delete" => "1",
            "write" | "append" => "2",
            "list" => "0 or 1",
            _ => unreachable!(),
        };
        return Err(format!("file helper '{name}' expects {expected} argument(s), got {}", args.len()));
    }

    let path_arg = |index: usize| -> Result<&str, String> {
        match args.get(index) {
            Some(Value::String(value)) => Ok(value),
            _ => Err(format!("file helper '{name}' expects string paths")),
        }
    };
    let content_arg = |index: usize| -> Result<&str, String> {
        match args.get(index) {
            Some(Value::String(value)) => Ok(value),
            _ => Err(format!("file helper '{name}' expects string content")),
        }
    };

    let result = match canonical {
        "read" => {
            let path = workspace_path(workspace, path_arg(0)?)?;
            let metadata = fs::metadata(&path)
                .map_err(|error| format!("cannot read file: {error}"))?;
            if !metadata.is_file() {
                return Err("read_text() expects a regular file".into());
            }
            if metadata.len() > MAX_FILE_BYTES {
                return Err("file exceeds the 5 MiB CS file-operation limit".into());
            }
            let text = fs::read_to_string(&path)
                .map_err(|error| format!("cannot read UTF-8 text file: {error}"))?;
            Value::String(text)
        }
        "write" | "append" => {
            let path = workspace_path(workspace, path_arg(0)?)?;
            let content = content_arg(1)?;
            if content.len() as u64 > MAX_FILE_BYTES {
                return Err("file content exceeds the 5 MiB CS file-operation limit".into());
            }
            match fs::symlink_metadata(&path) {
                Ok(metadata) => {
                    if metadata.file_type().is_symlink() || !metadata.is_file() {
                        return Err("write_text() and append_text() require a regular file path".into());
                    }
                }
                Err(error) if error.kind() == std::io::ErrorKind::NotFound => {}
                Err(error) => return Err(format!("cannot inspect target file: {error}")),
            }
            let current_size = fs::metadata(&path).map(|metadata| metadata.len()).unwrap_or(0);
            if canonical == "append" && current_size.saturating_add(content.len() as u64) > MAX_FILE_BYTES {
                return Err("file would exceed the 5 MiB CS file-operation limit".into());
            }
            let mut options = fs::OpenOptions::new();
            options.create(true).write(true);
            if canonical == "append" {
                options.append(true);
            } else {
                options.truncate(true);
            }
            let mut file = options.open(&path)
                .map_err(|error| format!("cannot write file: {error}"))?;
            file.write_all(content.as_bytes())
                .map_err(|error| format!("cannot write file: {error}"))?;
            Value::Bool(true)
        }
        "exists" => {
            let path = workspace_path(workspace, path_arg(0)?)?;
            Value::Bool(path.is_file())
        }
        "mkdir" => {
            create_workspace_directory(workspace, path_arg(0)?)?;
            Value::Bool(true)
        }
        "list" => {
            let path = if args.is_empty() {
                fs::canonicalize(workspace).map_err(|error| format!("cannot resolve workspace: {error}"))?
            } else if path_arg(0)? == "." {
                fs::canonicalize(workspace).map_err(|error| format!("cannot resolve workspace: {error}"))?
            } else {
                workspace_path(workspace, path_arg(0)?)?
            };
            let metadata = fs::symlink_metadata(&path)
                .map_err(|error| format!("cannot list directory: {error}"))?;
            if metadata.file_type().is_symlink() || !metadata.is_dir() {
                return Err("list_dir() expects a regular directory".into());
            }
            let mut names = fs::read_dir(path)
                .map_err(|error| format!("cannot list directory: {error}"))?
                .map(|entry| entry.map(|entry| entry.file_name().to_string_lossy().into_owned()))
                .collect::<Result<Vec<_>, _>>()
                .map_err(|error| format!("cannot read directory entry: {error}"))?;
            if names.len() > MAX_DIRECTORY_ENTRIES {
                return Err("directory contains more than 10,000 entries".into());
            }
            names.sort();
            Value::Array(names.into_iter().map(Value::String).collect())
        }
        "delete" => {
            let path = workspace_path(workspace, path_arg(0)?)?;
            match fs::symlink_metadata(&path) {
                Ok(metadata) if metadata.file_type().is_symlink() || !metadata.is_file() => {
                    return Err("delete_file() can only remove regular files".into());
                }
                Ok(_) => {
                    fs::remove_file(path).map_err(|error| format!("cannot delete file: {error}"))?;
                    Value::Bool(true)
                }
                Err(error) if error.kind() == std::io::ErrorKind::NotFound => Value::Bool(false),
                Err(error) => return Err(format!("cannot inspect file: {error}")),
            }
        }
        _ => unreachable!(),
    };

    Ok(Some(result))
}

struct Runtime {
    environment: Environment,
    functions: HashMap<String, Function>,
    output: Vec<String>,
    workspace: PathBuf,
    arguments: Vec<String>,
    callables: HashMap<u64, Callable>,
    next_callable_id: u64,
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
            Flow::Break => Err("'break' can only be used inside a loop".into()),
            Flow::LoopContinue => Err("'continue' can only be used inside a loop".into()),
            Flow::Return(_) => Err("'return' can only be used inside a function".into()),
        }
    }

    fn execute_statements(&mut self, statements: &[Statement]) -> Result<Flow, String> {
        for statement in statements {
            match statement {
                Statement::Assign { name, value, constant, .. } => {
                    let evaluated = self.evaluate(value)?;
                    if *constant {
                        self.environment.define(name.clone(), evaluated, true)?;
                    } else {
                        self.environment.assign(name, evaluated)?;
                    }
                }
                Statement::IndexAssign { name, index, value } => {
                    let index = self.evaluate(index)?;
                    let evaluated = self.evaluate(value)?;
                    self.environment.assign_index(name, index, evaluated)?;
                }
                Statement::Print(value) => {
                    let output = self.evaluate(value)?.to_string();
                    self.output.push(output);
                }
                Statement::Import(path) => return Err(format!("unresolved import '{path}'")),
                Statement::ImportAs { path, alias } => return Err(format!("unresolved import '{path}' as '{alias}'")),
                Statement::ImportNames { path, names } => return Err(format!("unresolved selective import from '{path}': {}", names.join(", "))),
                Statement::Function(_) => {}
                Statement::Return(value) => return Ok(Flow::Return(self.evaluate(value)?)),
                Statement::Throw(value) => {
                    let value = self.evaluate(value)?;
                    let message = match value {
                        Value::String(message) => message,
                        other => other.to_string(),
                    };
                    return Err(message);
                }
                Statement::Break => return Ok(Flow::Break),
                Statement::Continue => return Ok(Flow::LoopContinue),
                Statement::TryCatch { body, error_name, catch_body, finally_body } => {
                    let pending = match self.execute_block(body) {
                        Ok(flow) => Ok(flow),
                        Err(error) => {
                            self.environment.push();
                            let caught = (|| {
                                self.environment.define(error_name.clone(), Value::String(error), false)?;
                                self.execute_statements(catch_body)
                            })();
                            self.environment.pop();
                            caught
                        }
                    };

                    // A non-normal result from finally overrides the pending
                    // result; otherwise the original flow or error is preserved.
                    if let Some(finally_body) = finally_body {
                        match self.execute_block(finally_body) {
                            Ok(Flow::Continue) => {}
                            result => return result,
                        }
                    }

                    match pending {
                        Ok(Flow::Continue) => {}
                        Ok(flow) => return Ok(flow),
                        Err(error) => return Err(error),
                    }
                }
                Statement::If { condition, then_body, else_body } => {
                    let body = match self.evaluate(condition)? {
                        Value::Bool(true) => then_body,
                        Value::Bool(false) => else_body,
                        _ => return Err("if condition must be true or false".into()),
                    };
                    match self.execute_block(body)? {
                        Flow::Continue => {}
                        flow => return Ok(flow),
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
                        match self.execute_block(body)? {
                            Flow::Continue => {}
                            Flow::Break => break,
                            Flow::LoopContinue => continue,
                            Flow::Return(value) => return Ok(Flow::Return(value)),
                        }
                    }
                }
                Statement::For { name, end, body } => {
                    let flow = match self.evaluate(end)? {
                        Value::Number(end_value) => {
                            if end_value < 0 { return Err("for range cannot be negative".into()); }
                            if end_value > MAX_LOOP_ITERATIONS {
                                return Err("for range exceeds the safety limit of 1,000,000 iterations".into());
                            }
                            self.execute_for_values(name, (0..end_value).map(Value::Number), body)?
                        }
                        Value::Array(items) => self.execute_for_values(name, items, body)?,
                        Value::Map(items) => self.execute_for_values(
                            name,
                            items.into_keys().map(Value::String),
                            body,
                        )?,
                        Value::String(value) => self.execute_for_values(
                            name,
                            value.chars().map(|character| Value::String(character.to_string())),
                            body,
                        )?,
                        _ => return Err("for expects an integer, array, map, or string".into()),
                    };
                    match flow {
                        Flow::Continue => {}
                        Flow::Return(value) => return Ok(Flow::Return(value)),
                        Flow::Break | Flow::LoopContinue => unreachable!("for loop consumes loop control flow"),
                    }
                }
                Statement::Expression(expr) => { self.evaluate(expr)?; }
            }
        }
        Ok(Flow::Continue)
    }

    fn execute_for_values<I>(
        &mut self,
        name: &str,
        values: I,
        body: &[Statement],
    ) -> Result<Flow, String>
    where
        I: IntoIterator<Item = Value>,
    {
        self.environment.push();
        let result = (|| {
            self.environment.define(name.to_owned(), Value::Null, false)?;
            for (index, value) in values.into_iter().enumerate() {
                if index >= MAX_LOOP_ITERATIONS as usize {
                    return Err("loop stopped after the safety limit of 1,000,000 iterations".into());
                }
                self.environment.assign(name, value)?;
                match self.execute_block(body)? {
                    Flow::Continue => {}
                    Flow::Break => break,
                    Flow::LoopContinue => continue,
                    Flow::Return(value) => return Ok(Flow::Return(value)),
                }
            }
            Ok(Flow::Continue)
        })();
        self.environment.pop();
        result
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
            Expr::Decimal(value) => Ok(Value::Decimal(*value)),
            Expr::String(value) => Ok(Value::String(value.clone())),
            Expr::Bool(value) => Ok(Value::Bool(*value)),
            Expr::Null => Ok(Value::Null),
            Expr::Variable(name) => match self.environment.get(name) {
                Ok(value) => Ok(value),
                Err(error) => {
                    if let Some(function) = self.functions.get(name).cloned() {
                        self.store_callable(
                            function.params,
                            CallableBody::Block(function.body),
                            self.environment.clone(),
                        )
                    } else {
                        Err(error)
                    }
                }
            },
            Expr::Array(items) => {
                let values = items.iter().map(|item| self.evaluate(item))
                    .collect::<Result<Vec<_>, _>>()?;
                if values.len() > MAX_COLLECTION_ITEMS {
                    return Err("array exceeds the safety limit of 1,000,000 items".into());
                }
                Ok(Value::Array(values))
            }
            Expr::Map(entries) => {
                let mut values = BTreeMap::new();
                for (key_expr, value_expr) in entries {
                    let key = match self.evaluate(key_expr)? {
                        Value::String(key) => key,
                        _ => return Err("map keys must be strings".into()),
                    };
                    if values.contains_key(&key) {
                        return Err(format!("duplicate map key '{key}'"));
                    }
                    values.insert(key, self.evaluate(value_expr)?);
                }
                Ok(Value::Map(values))
            }
            Expr::Index(collection, index) => {
                let collection = self.evaluate(collection)?;
                let index = self.evaluate(index)?;
                match collection_index(&collection, &index)? {
                    Some(value) => Ok(value),
                    None => match (&collection, &index) {
                        (Value::Array(_), _) => Err("array index out of bounds".into()),
                        (Value::Map(_), Value::String(key)) => Err(format!("map key '{key}' does not exist")),
                        _ => Err("index does not exist".into()),
                    },
                }
            }
            Expr::Call(name, args) => self.call(name, args),
            Expr::Invoke(callee, args) => {
                let callable = self.evaluate(callee)?;
                let mut values = Vec::with_capacity(args.len());
                for arg in args { values.push(self.evaluate(arg)?); }
                self.invoke_callable(callable, values)
            }
            Expr::Lambda(params, body) => self.store_callable(
                params.clone(),
                CallableBody::Expression((**body).clone()),
                self.environment.clone(),
            ),
            Expr::Unary(operator, value) => {
                let value = self.evaluate(value)?;
                match (operator, value) {
                    (UnaryOp::Negate, Value::Number(number)) =>
                        number.checked_neg().map(Value::Number).ok_or_else(|| "integer overflow".into()),
                    (UnaryOp::Negate, Value::Decimal(number)) => decimal_result(-number),
                    (UnaryOp::Not, Value::Bool(value)) => Ok(Value::Bool(!value)),
                    (UnaryOp::Negate, _) => Err("unary '-' requires a number".into()),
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
        let mut values = Vec::with_capacity(args.len());
        for arg in args { values.push(self.evaluate(arg)?); }
        // User-defined functions take precedence over built-ins, so names such
        // as `sum` can be reused without losing the standard library.
        if let Some(function) = self.functions.get(name).cloned() {
            if args.len() != function.params.len() {
                return Err(format!("function '{name}' expects {} argument(s), got {}", function.params.len(), args.len()));
            }
            self.environment.push();
            let result = (|| {
                for (param, value) in function.params.iter().zip(values.into_iter()) {
                    self.environment.define(param.name.clone(), value, false)?;
                }
                match self.execute_statements(&function.body)? {
                    Flow::Continue => Ok(Value::Null),
                    Flow::Return(value) => Ok(value),
                    Flow::Break => Err("'break' cannot escape a function".into()),
                    Flow::LoopContinue => Err("'continue' cannot escape a function".into()),
                }
            })();
            self.environment.pop();
            return result;
        }
        if let Ok(value) = self.environment.get(name) {
            if matches!(value, Value::Function(_)) {
                return self.invoke_callable(value, values);
            }
            return Err(format!("value '{name}' is not callable"));
        }
        if let Some(value) = self.callback_builtin(name, &values)? { return Ok(value); }
        if let Some(value) = string_builtin(name, &values)? { return Ok(value); }
        if let Some(value) = math_builtin(name, &values)? { return Ok(value); }
        if let Some(value) = json_builtin(name, &values)? { return Ok(value); }
        if let Some(value) = file_builtin(&self.workspace, name, &values)? { return Ok(value); }
        if let Some(value) = collection_builtin(name, &values)? { return Ok(value); }
        match name {
            "args" | "argumentos" if values.is_empty() => {
                return Ok(Value::Array(self.arguments.iter().cloned().map(Value::String).collect()));
            }
            "argc" | "cantidad_argumentos" if values.is_empty() => {
                return Ok(Value::Number(self.arguments.len() as i64));
            }
            "arg" | "argumento" if values.len() == 1 => {
                let index = match &values[0] {
                    Value::Number(value) if *value >= 0 => *value as usize,
                    _ => return Err("arg() index must be a non-negative integer".into()),
                };
                return Ok(self.arguments.get(index).cloned().map(Value::String).unwrap_or(Value::Null));
            }
            "args" | "argumentos" | "argc" | "cantidad_argumentos" | "arg" | "argumento" => {
                return Err(format!("invalid argument count or type for '{name}'"));
            }
            _ => {}
        }
        if name == "page" {
            if values.len() != 2 {
                return Err(format!("HTML helper 'page' expects 2 argument(s), got {}", values.len()));
            }
            let title = match &values[0] {
                Value::String(value) => escape_html(value),
                _ => return Err("HTML helper 'page' accepts string arguments only".into()),
            };
            let body = match &values[1] {
                Value::String(value) => value.clone(),
                _ => return Err("HTML helper 'page' accepts string arguments only".into()),
            };
            return Ok(Value::String(format!(
                "<!doctype html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n<title>{title}</title>\n</head>\n<body>\n{body}\n</body>\n</html>"
            )));
        }
        if let Some(value) = builtin(name, values.clone())? { return Ok(value); }
        Err(format!("undefined function '{name}'"))
    }

    fn store_callable(
        &mut self,
        params: Vec<crate::parser::Parameter>,
        body: CallableBody,
        captured: Environment,
    ) -> Result<Value, String> {
        if self.callables.len() >= MAX_CALLABLES {
            return Err("program exceeded the safety limit of 100,000 function values".into());
        }
        let id = self.next_callable_id;
        self.next_callable_id = self.next_callable_id.checked_add(1)
            .ok_or_else(|| "function value identifier overflow".to_owned())?;
        self.callables.insert(id, Callable { params, body, captured });
        Ok(Value::Function(id))
    }

    fn invoke_callable(&mut self, value: Value, arguments: Vec<Value>) -> Result<Value, String> {
        let id = match value {
            Value::Function(id) => id,
            _ => return Err("value is not callable; expected a function".into()),
        };
        let callable = self.callables.get(&id).cloned()
            .ok_or_else(|| "function value is no longer available".to_owned())?;
        if arguments.len() != callable.params.len() {
            return Err(format!("function expects {} argument(s), got {}", callable.params.len(), arguments.len()));
        }

        let previous = std::mem::replace(&mut self.environment, callable.captured);
        self.environment.push();
        let result = (|| {
            for (parameter, value) in callable.params.iter().zip(arguments.into_iter()) {
                self.environment.define(parameter.name.clone(), value, false)?;
            }
            match &callable.body {
                CallableBody::Expression(expression) => self.evaluate(expression),
                CallableBody::Block(body) => match self.execute_statements(body)? {
                    Flow::Continue => Ok(Value::Null),
                    Flow::Return(value) => Ok(value),
                    Flow::Break => Err("'break' cannot escape a function".into()),
                    Flow::LoopContinue => Err("'continue' cannot escape a function".into()),
                },
            }
        })();
        self.environment.pop();
        self.environment = previous;
        result
    }

    fn callback_builtin(&mut self, name: &str, args: &[Value]) -> Result<Option<Value>, String> {
        let normalized = match name {
            "map" | "mapear" => "map",
            "filter" | "filtrar" => "filter",
            "each" | "for_each" | "para_cada" => "each",
            "reduce" | "reducir" => "reduce",
            _ => return Ok(None),
        };
        let expected = if normalized == "reduce" { 3 } else { 2 };
        if args.len() != expected {
            return Err(format!("{name}() expects {expected} argument(s), got {}", args.len()));
        }
        let items = match &args[0] {
            Value::Array(items) => items.clone(),
            _ => return Err(format!("{name}() expects an array as its first argument")),
        };
        if items.len() > MAX_COLLECTION_ITEMS {
            return Err(format!("{name}() input exceeds the collection safety limit"));
        }
        let callback = args[expected - 1].clone();
        if !matches!(callback, Value::Function(_)) {
            return Err(format!("{name}() callback must be a function"));
        }
        match normalized {
            "map" => {
                let mut mapped = Vec::with_capacity(items.len());
                for item in items {
                    mapped.push(self.invoke_callable(callback.clone(), vec![item])?);
                }
                Ok(Some(Value::Array(mapped)))
            }
            "filter" => {
                let mut filtered = Vec::with_capacity(items.len());
                for item in items {
                    match self.invoke_callable(callback.clone(), vec![item.clone()])? {
                        Value::Bool(true) => filtered.push(item),
                        Value::Bool(false) => {}
                        _ => return Err("filter() callback must return a boolean".into()),
                    }
                }
                Ok(Some(Value::Array(filtered)))
            }
            "each" => {
                for item in items {
                    self.invoke_callable(callback.clone(), vec![item])?;
                }
                Ok(Some(Value::Null))
            }
            "reduce" => {
                let mut accumulator = args[1].clone();
                for item in items {
                    accumulator = self.invoke_callable(callback.clone(), vec![accumulator, item])?;
                }
                Ok(Some(accumulator))
            }
            _ => unreachable!(),
        }
    }

    fn binary_operation(left: Value, operator: &BinaryOp, right: Value) -> Result<Value, String> {
        use BinaryOp::*;
        match operator {
            Equal | NotEqual => {
                let equal = match (&left, &right) {
                    (Value::Number(_), Value::Decimal(_)) | (Value::Decimal(_), Value::Number(_)) => {
                        numeric_value(&left) == numeric_value(&right)
                    }
                    _ => left == right,
                };
                Ok(Value::Bool(if matches!(*operator, Equal) { equal } else { !equal }))
            }
            Add => match (left, right) {
                (Value::Number(a), Value::Number(b)) =>
                    a.checked_add(b).map(Value::Number).ok_or_else(|| "integer overflow".into()),
                (Value::String(a), Value::String(b)) => Ok(Value::String(a + &b)),
                (left, right) => match (numeric_value(&left), numeric_value(&right)) {
                    (Some(a), Some(b)) => decimal_result(a + b),
                    _ => Err("'+' requires two numbers or two strings".into()),
                },
            },
            Subtract | Multiply | Divide | Remainder => match (left, right) {
                (Value::Number(a), Value::Number(b)) => {
                    match operator {
                        Subtract => a.checked_sub(b).map(Value::Number).ok_or_else(|| "integer overflow".into()),
                        Multiply => a.checked_mul(b).map(Value::Number).ok_or_else(|| "integer overflow".into()),
                        Divide => {
                            if b == 0 { return Err("division by zero".into()); }
                            let remainder = a.checked_rem(b).ok_or_else(|| "integer overflow".to_owned())?;
                            if remainder == 0 {
                                a.checked_div(b).map(Value::Number).ok_or_else(|| "integer overflow".into())
                            } else {
                                decimal_result(a as f64 / b as f64)
                            }
                        }
                        Remainder => {
                            if b == 0 { return Err("remainder by zero".into()); }
                            a.checked_rem(b).map(Value::Number).ok_or_else(|| "integer overflow".into())
                        }
                        _ => unreachable!(),
                    }
                }
                (left, right) => {
                    let a = numeric_value(&left).ok_or_else(|| "arithmetic operators require numbers".to_owned())?;
                    let b = numeric_value(&right).ok_or_else(|| "arithmetic operators require numbers".to_owned())?;
                    let result = match operator {
                        Subtract => a - b,
                        Multiply => a * b,
                        Divide => {
                            if b == 0.0 { return Err("division by zero".into()); }
                            a / b
                        }
                        Remainder => {
                            if b == 0.0 { return Err("remainder by zero".into()); }
                            a % b
                        }
                        _ => unreachable!(),
                    };
                    decimal_result(result)
                }
            },
            Less | LessEqual | Greater | GreaterEqual => {
                let ordering = match (&left, &right) {
                    (Value::Number(a), Value::Number(b)) => Some(a.cmp(b)),
                    (Value::Decimal(a), Value::Decimal(b)) => a.partial_cmp(b),
                    (Value::String(a), Value::String(b)) => a.partial_cmp(b),
                    _ => match (numeric_value(&left), numeric_value(&right)) {
                        (Some(a), Some(b)) => a.partial_cmp(&b),
                        _ => return Err("comparison requires two numbers or two strings".into()),
                    },
                }.ok_or_else(|| "comparison requires finite numbers or two strings".to_owned())?;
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
    use super::{run, run_in_workspace};
    use crate::{lexer, parser};

    fn execute(source: &str) -> Result<Vec<String>, String> {
        let tokens = lexer::lex(source)?;
        let program = parser::parse(tokens)?;
        run(&program)
    }

    #[test]
    fn html_helpers_escape_text_and_build_a_document() {
        let source = r#"
body = div(h1("Hello CS") + p("5 < 7 & 8 > 2") + button("Start"))
print(page("CS site", body))
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let html = super::build_web(&program).unwrap();
        assert!(html.starts_with("<!doctype html>"));
        assert!(html.contains("<h1>Hello CS</h1>"));
        assert!(html.contains("5 &lt; 7 &amp; 8 &gt; 2"));
        assert!(html.contains("<button>Start</button>"));
        assert!(html.contains("<title>CS site</title>"));
    }

    #[test]
    fn links_reject_javascript_urls() {
        let result = execute(r#"print(a("click", "javascript:alert(1)"))"#);
        assert_eq!(result.unwrap_err(), "unsafe URL scheme in link; use http(s), mailto, or a relative URL");
    }

    #[test]
    fn stylesheet_and_script_helpers_emit_safe_asset_tags() {
        let result = execute(r#"print(stylesheet("/styles/site.css") + script("/scripts/site.js"))"#).unwrap();
        assert!(result[0].contains("<link rel=\"stylesheet\" href=\"/styles/site.css\">"));
        assert!(result[0].contains("<script src=\"/scripts/site.js\" defer></script>"));
    }

    #[test]
    fn script_helper_rejects_executable_urls() {
        let result = execute(r#"print(script("javascript:alert(1)"))"#);
        assert_eq!(result.unwrap_err(), "unsafe URL scheme in script; use http(s) or a relative URL");
    }

    #[test]
    fn reusable_components_support_semantic_tags_classes_and_images() {
        let source = r#"
card = classed("article", "card featured", article(
    h2("News") + p("A reusable component") + img("images/cover.png", "Cover")
))
print(page("Components", card))
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let html = super::build_web(&program).unwrap();
        assert!(html.contains("<article class=\"card featured\">"));
        assert!(html.contains("<article><h2>News</h2>"));
        assert!(html.contains("<img src=\"images/cover.png\" alt=\"Cover\" loading=\"lazy\" decoding=\"async\">"));
    }

    #[test]
    fn classed_rejects_unapproved_tags() {
        let result = execute(r#"print(classed("script", "bad", "alert(1)"))"#);
        assert_eq!(result.unwrap_err(), "unsupported HTML tag 'script' in classed");
    }

    #[test]
    fn images_reject_javascript_urls() {
        let result = execute(r#"print(img("javascript:alert(1)", "bad"))"#);
        assert_eq!(result.unwrap_err(), "unsafe URL scheme in image; use http(s) or a relative URL");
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

    #[test]
    fn throw_creates_catchable_errors_and_converts_non_string_values() {
        let source = r#"
try {
    throw "custom failure"
} catch error {
    print(error)
}

try {
    lanzar 42
} catch error {
    print(error)
}

try {
    try {
        throw "first"
    } catch inner {
        throw "second"
    }
} catch outer {
    print(outer)
}
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "custom failure", "42", "second"
        ]);
    }

    #[test]
    fn uncaught_throw_reaches_the_caller() {
        assert_eq!(execute(r#"throw "fatal""#).unwrap_err(), "fatal");
    }

    #[test]
    fn try_catches_runtime_errors_and_exposes_the_message() {
        use std::{fs, time::{SystemTime, UNIX_EPOCH}};
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let root = std::env::temp_dir().join(format!("cs-catch-{}-{nonce}", std::process::id()));
        fs::create_dir_all(&root).unwrap();
        let source = r#"
try {
    print(read_text("missing.txt"))
    print("unreachable")
} catch error {
    print("caught")
    print(contains(error, "cannot read file"))
}
try {
    write_text("safe.txt", "ready")
} catch failure {
    print("unexpected")
}
print(read_text("safe.txt"))
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        assert_eq!(super::run_in_workspace(&program, &root, &[]).unwrap(), vec!["caught", "true", "ready"]);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn try_catch_preserves_return_break_and_continue_flow() {
        let source = r#"
fn find_value() -> number {
    for value in range(5) {
        try {
            if value == 2 {
                return value
            }
        } catch error {
            return -1
        }
    }
    return 9
}
print(find_value())
count = 0
for value in range(5) {
    try {
        if value < 2 {
            continue
        }
        if value == 4 {
            break
        }
    } catch error {
        count = count + 100
    }
    count = count + 1
}
print(count)
"#;
        assert_eq!(execute(source).unwrap(), vec!["2", "2"]);
    }

    #[test]
    fn anonymous_functions_and_callbacks_support_named_and_inline_functions() {
        let source = r#"
fn double(value: number) -> number {
    return value * 2
}
fn announce(value) {
    print(value)
}
triple = fn (value: number) => value * 3
numbers = [1, 2, 3, 4]
print(triple(5))
print(map(numbers, fn (value) => value * 2))
print(map(numbers, double))
print(filter(numbers, fn (value) => value > 2))
print(reduce(numbers, 0, fn (total, value) => total + value))
each([7, 8], announce)
print(type(triple))
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "15", "[2, 4, 6, 8]", "[2, 4, 6, 8]", "[3, 4]", "10", "7", "8", "function"
        ]);
    }

    #[test]
    fn callbacks_reject_invalid_values_and_signatures() {
        assert_eq!(execute("print(map([1], 42))").unwrap_err(), "map() callback must be a function");
        assert_eq!(execute("print(filter([1], fn (value) => value + 1))").unwrap_err(), "filter() callback must return a boolean");
        assert!(execute("print(map([1], fn () => 2))").unwrap_err().contains("expects 0 argument(s)"));
    }

    #[test]
    fn finally_runs_after_success_and_error_recovery() {
        let source = r#"
try {
    print("work")
} catch error {
    print("not reached")
} finally {
    print("success cleanup")
}
try {
    throw "custom failure"
} catch error {
    print("caught " + error)
} finally {
    print("error cleanup")
}
try {
    try {
        throw "first"
    } catch inner {
        throw "second"
    } finally {
        print("inner cleanup")
    }
} catch outer {
    print(outer)
} finally {
    print("outer cleanup")
}
try {
    try {
        throw "original"
    } catch inner {
        throw "catch error"
    } finally {
        throw "finally error"
    }
} catch outer {
    print(outer)
}
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "work", "success cleanup", "caught custom failure", "error cleanup",
            "inner cleanup", "second", "outer cleanup", "finally error"
        ]);
    }

    #[test]
    fn finally_preserves_or_overrides_return_break_and_continue() {
        let source = r#"
fn find_value() -> number {
    try {
        return 7
    } catch error {
        return -1
    } finally {
        print("function cleanup")
    }
}
fn override_value() -> number {
    try {
        return 1
    } catch error {
        return 2
    } finally {
        return 3
    }
}
print(find_value())
print(override_value())
count = 0
for value in range(4) {
    try {
        if value < 2 {
            continue
        }
        if value == 3 {
            break
        }
    } catch error {
        count = count + 100
    } finally {
        count = count + 1
    }
    count = count + 10
}
print(count)
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "function cleanup", "7", "3", "14"
        ]);
    }

    #[test]
    fn errors_in_catch_blocks_propagate_outward() {
        let source = r#"
try {
    print(json_parse("{bad}"))
} catch error {
    print(json_parse(42))
}
"#;
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        let root = std::env::temp_dir();
        assert_eq!(
            super::run_in_workspace(&program, &root, &[]).unwrap_err(),
            "json_parse() expects a string"
        );
    }
    #[test]
    fn file_helpers_read_write_append_list_and_delete_inside_workspace() {
        use std::{fs, path::PathBuf, time::{SystemTime, UNIX_EPOCH}};
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let root = std::env::temp_dir().join(format!("cs-file-api-{}-{nonce}", std::process::id()));
        fs::create_dir_all(&root).unwrap();
        let program = parser::parse(lexer::lex(r#"
create_dir("data/logs")
write_text("data/message.txt", "Hola")
append_text("data/message.txt", " CS")
write_text("data/logs/app.txt", "ready")
print(read_text("data/message.txt"))
print(file_exists("data/message.txt"))
print(list_dir("data"))
print(delete_file("data/logs/app.txt"))
print(file_exists("data/logs/app.txt"))
"#).unwrap()).unwrap();
        let output = run_in_workspace(&program, &root, &[]).unwrap();
        assert_eq!(output, vec![
            "Hola CS", "true", "[\"logs\", \"message.txt\"]", "true", "false"
        ]);
        assert_eq!(fs::read_to_string(root.join("data/message.txt")).unwrap(), "Hola CS");
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn file_helpers_reject_traversal_absolute_paths_and_symlinks() {
        use std::{fs, time::{SystemTime, UNIX_EPOCH}};
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let root = std::env::temp_dir().join(format!("cs-file-safe-{}-{nonce}", std::process::id()));
        let outside = root.with_extension("outside");
        fs::create_dir_all(&root).unwrap();
        fs::write(&outside, "secret").unwrap();
        let source = "print(read_text(\"../outside\"))";
        let program = parser::parse(lexer::lex(source).unwrap()).unwrap();
        assert!(run_in_workspace(&program, &root, &[]).unwrap_err().contains("safe relative paths"));
        let source = format!("print(read_text({:?}))", outside.to_string_lossy());
        let program = parser::parse(lexer::lex(&source).unwrap()).unwrap();
        assert!(run_in_workspace(&program, &root, &[]).unwrap_err().contains("safe relative paths"));
        #[cfg(unix)] {
            use std::os::unix::fs::symlink;
            symlink(&outside, root.join("linked.txt")).unwrap();
            let program = parser::parse(lexer::lex("print(read_text(\"linked.txt\"))").unwrap()).unwrap();
            assert!(run_in_workspace(&program, &root, &[]).unwrap_err().contains("symbolic links"));
        }
        fs::remove_file(outside).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn runtime_exposes_command_line_arguments() {
        let program = parser::parse(lexer::lex(r#"
print(args())
print(argc())
print(arg(0))
print(arg(9))
"#).unwrap()).unwrap();
        let output = run_in_workspace(
            &program,
            &std::env::current_dir().unwrap(),
            &["hello".to_owned(), "42".to_owned()],
        ).unwrap();
        assert_eq!(output, vec!["[\"hello\", \"42\"]", "2", "hello", "null"]);
    }

    #[test]
    fn collection_helpers_reverse_slice_sort_sum_average_and_deduplicate() {
        let source = r#"
print(reverse([1, 2, 3]))
print(invertir("Ángel"))
print(slice([0, 1, 2, 3, 4], 1, 4))
print(slice([0, 1, 2, 3, 4], -3))
print(slice("mañana", 1, 4))
print(sort([3, 1, 2, 1]))
print(ordenar(["z", "a", "m"]))
print(sum([1, 2, 3]))
print(suma([1, 2.5, 3]))
print(average([1, 2, 3]))
print(unique([1, 1.0, 2, 2.0, 1, 3]))
print(unicos(["a", "b", "a"]))
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "[3, 2, 1]", "legnÁ", "[1, 2, 3]", "[2, 3, 4]", "aña",
            "[1, 1, 2, 3]", "[\"a\", \"m\", \"z\"]", "6", "6.5", "2",
            "[1, 2, 3]", "[\"a\", \"b\"]"
        ]);
    }

    #[test]
    fn collection_helpers_reject_invalid_inputs() {
        assert_eq!(execute("print(reverse(42))").unwrap_err(), "reverse() expects an array or string");
        assert_eq!(execute("print(slice([1, 2], 1.5))").unwrap_err(), "slice() indexes must be integers");
        assert_eq!(execute(r#"print(sort([1, "two"]))"#).unwrap_err(), "sort() accepts arrays containing only numbers or only strings");
        assert_eq!(execute(r#"print(sum(["one"]))"#).unwrap_err(), "sum() accepts arrays containing only numbers");
        assert_eq!(execute("print(average([]))").unwrap_err(), "average() cannot calculate the average of an empty array");
    }

    #[test]
    fn user_functions_can_shadow_builtin_names() {
        let source = r#"
fn sum(left: number, right: number) -> number {
    return left + right
}
print(sum(20, 22))
"#;
        assert_eq!(execute(source).unwrap(), vec!["42"]);
    }

    #[test]
    fn range_supports_start_stop_and_positive_or_negative_steps() {
        let source = r#"
print(range(5))
print(range(2, 8, 2))
print(range(5, -1, -2))
total = 0
for value in range(2, 8, 2) {
    total = total + value
}
print(total)
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "[0, 1, 2, 3, 4]", "[2, 4, 6]", "[5, 3, 1]", "12"
        ]);
    }

    #[test]
    fn range_rejects_zero_steps_non_integer_arguments_and_overflow() {
        assert_eq!(execute("print(range(1, 5, 0))").unwrap_err(), "range() step cannot be zero");
        assert_eq!(execute("print(range(1.5))").unwrap_err(), "range() arguments must be integers");
        assert_eq!(execute("print(range(9223372036854775806, 9223372036854775807, 2))").unwrap_err(), "range() integer overflow");
    }
    #[test]
    fn break_and_continue_work_in_nested_control_flow() {
        let source = r#"
count = 0
for number in 6 {
    if number == 1 {
        continue
    }
    if number == 4 {
        break
    }
    count = count + number
}
print(count)

index = 0
while index < 10 {
    index = index + 1
    if index < 3 {
        continue
    }
    if index == 5 {
        break
    }
    print(index)
}
"#;
        assert_eq!(execute(source).unwrap(), vec!["5", "3", "4"]);
    }
    #[test]
    fn math_helpers_cover_common_numeric_operations() {
        let source = r#"
print(abs(-10))
print(absoluto(-2.5))
print(min(4, 2.5))
print(max(4, 2.5))
print(floor(2.9))
print(ceil(2.1))
print(round(2.6))
print(sqrt(9))
print(pow(2, 3))
print(clamp(15, 0, 10))
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "10", "2.5", "2.5", "4", "2", "3", "3", "3", "8", "10"
        ]);
    }

    #[test]
    fn math_helpers_reject_invalid_domains_and_ranges() {
        assert_eq!(execute("print(sqrt(-1))").unwrap_err(), "sqrt() cannot accept a negative number");
        assert_eq!(execute("print(clamp(5, 10, 0))").unwrap_err(), "clamp() minimum cannot be greater than maximum");
        assert_eq!(execute("print(abs(\"not a number\"))").unwrap_err(), "math helper 'abs' accepts numbers only");
    }

    #[test]
    fn json_helpers_parse_serialize_and_round_trip_nested_values() {
        let source = r#"
data = {"nombre": "Ángel", "active": true, "scores": [1, 2.5, null]}
encoded = json_stringify(data)
decoded = json_parse(encoded)
print(decoded["nombre"])
print(decoded["active"])
print(decoded["scores"][0])
print(decoded["scores"][1])
print(json_stringify(json_parse("{\"ok\":true}")))
print(a_json([1, "two", false]))
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "Ángel", "true", "1", "2.5", r#"{"ok":true}"#, r#"[1,"two",false]"#
        ]);
    }

    #[test]
    fn json_pretty_formats_and_json_parse_reports_invalid_input() {
        let pretty = execute(r#"print(json_pretty({"ok": true}))"#).unwrap();
        assert_eq!(pretty, vec!["{\n  \"ok\": true\n}"]);
        assert!(execute(r#"print(json_parse("{bad}"))"#).unwrap_err().starts_with("json_parse() invalid JSON:"));
        assert_eq!(execute("print(json_parse(42))").unwrap_err(), "json_parse() expects a string");
    }

    #[test]
    fn string_helpers_support_transformations_and_searches() {
        let source = r#"
print(upper("mañana"))
print(lower("HOLA CS"))
print(trim("  CS language  "))
print(join(split("red,green,blue", ","), "|"))
print(replace("Hola Angel", "Angel", "CS"))
print(starts_with("programar", "pro"))
print(ends_with("archivo.cs", ".cs"))
print(mayusculas("hola"))
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "MAÑANA",
            "hola cs",
            "CS language",
            "red|green|blue",
            "Hola CS",
            "true",
            "true",
            "HOLA",
        ]);
    }

    #[test]
    fn string_helpers_reject_invalid_arguments() {
        assert_eq!(
            execute(r#"print(split("a,b", ""))"#).unwrap_err(),
            "split() separator cannot be empty"
        );
        assert_eq!(
            execute(r#"print(replace("abc", "", "x"))"#).unwrap_err(),
            "replace() search text cannot be empty"
        );
        assert_eq!(
            execute("print(upper(42))").unwrap_err(),
            "string helper 'upper' accepts string arguments only"
        );
    }

    #[test]
    fn decimal_math_supports_mixed_numbers_and_fractional_division() {
        let source = r#"
price = 19.99
discount = 2.50
print(price + discount)
print(5 / 2)
print(12.0 / 4.0)
print(-1.25 * 2)
print(10 % 4.0)
print(1 == 1.0)
print(1.5 < 2)
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "22.49", "2.5", "3", "-2.5", "2", "true", "true"
        ]);
    }

    #[test]
    fn integer_arithmetic_keeps_exact_integer_results() {
        assert_eq!(execute(r#"print(10 / 2)
print(10 % 3)"#).unwrap(), vec!["5", "1"]);
    }

    #[test]
    fn decimal_values_cannot_be_used_as_array_indexes() {
        assert_eq!(
            execute(r#"items = [10, 20]
print(items[1.0])"#),
            Err("array index must be an integer".into())
        );
    }

    #[test]
    fn arrays_maps_and_nested_indexing_work() {
        let source = r#"
items = [10, 20, 30]
user = {"name": "Ada", "meta": {"active": true}}
print(items[1])
print(user["name"])
print(user["meta"]["active"])
print(len(items))
print(len(user))
"#;
        assert_eq!(execute(source).unwrap(), vec!["20", "Ada", "true", "3", "2"]);
    }

    #[test]
    fn arrays_and_maps_can_be_updated_and_queried() {
        let source = r#"
items = [1, 2]
items[0] = 7
items = append(items, 3)
profile = {"name": "Ada"}
profile["age"] = 37
profile = set(profile, "city", "London")
print(items)
print(profile)
print(get(profile, "missing", "guest"))
print(contains(profile, "name"))
print(join(keys(profile), ","))
print(remove(items, 1))
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "[7, 2, 3]",
            r#"{"age": 37, "city": "London", "name": "Ada"}"#,
            "guest",
            "true",
            "age,city,name",
            "[7, 3]",
        ]);
    }

    #[test]
    fn collection_indexes_validate_bounds_and_types() {
        assert_eq!(
            execute(r#"items = [1]
print(items[2])"#).unwrap_err(),
            "array index out of bounds"
        );
        assert_eq!(
            execute(r#"profile = {"name": "Ada"}
print(profile[0])"#).unwrap_err(),
            "map index must be a string"
        );
        assert_eq!(
            execute(r#"items = [1]
items[-1] = 2"#).unwrap_err(),
            "array index cannot be negative"
        );
    }

    #[test]
    fn maps_require_unique_string_keys() {
        assert_eq!(execute(r#"profile = {1: "bad"}"#).unwrap_err(), "map keys must be strings");
        assert_eq!(execute(r#"profile = {"name": "Ada", "name": "Grace"}"#).unwrap_err(), "duplicate map key 'name'");
    }

    #[test]
    fn constants_cannot_be_changed_through_collection_indexes() {
        assert_eq!(
            execute(r#"const items = [1]
items[0] = 2"#).unwrap_err(),
            "cannot change constant 'items'"
        );
    }

    #[test]
    fn collection_builtins_check_argument_types() {
        assert_eq!(execute("print(append(1, 2))").unwrap_err(), "append() expects an array as its first argument");
        assert_eq!(execute(r#"print(join([1, 2], ","))"#).unwrap_err(), "join() only accepts arrays of strings");
    }

    #[test]
    fn for_loops_iterate_arrays_maps_strings_and_numeric_ranges() {
        let source = r#"
items = ["red", "blue"]
for item in items {
    print(item)
}

profile = {"name": "Ada", "city": "London"}
for key in profile {
    print(key)
}

for character in "CS" {
    print(character)
}

for number in 2 {
    print(number)
}
"#;
        assert_eq!(execute(source).unwrap(), vec![
            "red", "blue", "city", "name", "C", "S", "0", "1"
        ]);
    }

    #[test]
    fn for_loop_rejects_unsupported_values() {
        assert_eq!(
            execute(r#"for item in true {
    print(item)
}"#).unwrap_err(),
            "for expects an integer, array, map, or string"
        );
    }

}
