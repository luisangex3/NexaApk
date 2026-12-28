use std::{
    collections::{HashMap, HashSet},
    fs,
    path::{Component, Path, PathBuf},
};

use crate::{lexer, parser::{self, Expr, Program, Statement}};

pub fn load_entry(entry: &Path) -> Result<Program, String> {
    let entry = fs::canonicalize(entry)
        .map_err(|error| format!("cannot resolve source file '{}': {error}", entry.display()))?;
    let root = entry.parent()
        .ok_or_else(|| "source file has no parent directory".to_owned())?
        .to_path_buf();
    load_within(&entry, &root)
}

pub fn load_within(entry: &Path, root: &Path) -> Result<Program, String> {
    let root = fs::canonicalize(root)
        .map_err(|error| format!("cannot resolve source root '{}': {error}", root.display()))?;
    let entry = fs::canonicalize(entry)
        .map_err(|error| format!("cannot resolve entry file '{}': {error}", entry.display()))?;
    if !entry.starts_with(&root) {
        return Err("source file resolves outside the allowed project folder".into());
    }

    let mut loaded = HashSet::new();
    let mut active = Vec::new();
    let mut function_origins = HashMap::new();
    let mut namespace_functions = HashMap::new();
    let mut output = Vec::new();
    visit(&entry, &root, "", &mut loaded, &mut active, &mut function_origins, &mut namespace_functions, &mut output)?;
    Ok(output)
}

fn visit(
    path: &Path,
    root: &Path,
    namespace: &str,
    loaded: &mut HashSet<(PathBuf, String)>,
    active: &mut Vec<PathBuf>,
    function_origins: &mut HashMap<String, PathBuf>,
    namespace_functions: &mut HashMap<String, HashSet<String>>,
    output: &mut Program,
) -> Result<(), String> {
    let canonical = fs::canonicalize(path)
        .map_err(|error| format!("cannot resolve imported file '{}': {error}", path.display()))?;
    if !canonical.starts_with(root) {
        return Err(format!(
            "import '{}' resolves outside the allowed source folder",
            path.display()
        ));
    }
    if canonical.extension().and_then(|value| value.to_str()) != Some("cs") {
        return Err(format!("import '{}' must use the .cs extension", path.display()));
    }
    if active.contains(&canonical) {
        let chain = active.iter()
            .chain(std::iter::once(&canonical))
            .map(|entry| entry.strip_prefix(root).unwrap_or(entry).display().to_string())
            .collect::<Vec<_>>()
            .join(" -> ");
        return Err(format!("cyclic CS import detected: {chain}"));
    }
    let load_key = (canonical.clone(), namespace.to_owned());
    if loaded.contains(&load_key) {
        return Ok(());
    }

    let source = fs::read_to_string(&canonical)
        .map_err(|error| format!("cannot read '{}': {error}", canonical.display()))?;
    let tokens = lexer::lex(&source)
        .map_err(|error| format!("{}: {error}", canonical.display()))?;
    let program = parser::parse(tokens)
        .map_err(|error| format!("{}: {error}", canonical.display()))?;
    reject_nested_imports(&program, &canonical)?;

    let mut local_functions = HashMap::new();
    let mut public_names = HashSet::new();
    for statement in &program {
        if let Statement::Function(function) = statement {
            let resolved = if function.is_public {
                if namespace.is_empty() {
                    function.name.clone()
                } else {
                    qualify(namespace, &function.name)
                }
            } else {
                private_symbol(&canonical, namespace, &function.name)
            };
            local_functions.insert(function.name.clone(), resolved);
            if function.is_public {
                public_names.insert(function.name.clone());
            }
        }
    }
    namespace_functions.entry(namespace.to_owned())
        .or_default()
        .extend(public_names);

    active.push(canonical.clone());
    for statement in program {
        match statement {
            Statement::Import(import_path) => {
                let relative = validate_import_path(&import_path)?;
                let parent = canonical.parent()
                    .ok_or_else(|| format!("cannot resolve import base for '{}'", canonical.display()))?;
                let imported = resolve_import(parent, &relative)?;
                if let Err(error) = visit(&imported, root, namespace, loaded, active, function_origins, namespace_functions, output) {
                    active.pop();
                    return Err(error);
                }
            }
            Statement::ImportAs { path: import_path, alias } => {
                let relative = validate_import_path(&import_path)?;
                let parent = canonical.parent()
                    .ok_or_else(|| format!("cannot resolve import base for '{}'", canonical.display()))?;
                let imported = resolve_import(parent, &relative)?;
                let child_namespace = qualify(namespace, &alias);
                if let Err(error) = visit(&imported, root, &child_namespace, loaded, active, function_origins, namespace_functions, output) {
                    active.pop();
                    return Err(error);
                }
            }
            Statement::ImportNames { path: import_path, names } => {
                let relative = validate_import_path(&import_path)?;
                let parent = canonical.parent()
                    .ok_or_else(|| format!("cannot resolve import base for '{}'", canonical.display()))?;
                let imported = resolve_import(parent, &relative)?;
                if let Err(error) = visit_selective(
                    &imported, root, namespace, &names, loaded, active,
                    function_origins, namespace_functions, output,
                ) {
                    active.pop();
                    return Err(error);
                }
            }
            mut other => {
                let visible_functions = namespace_functions.get(namespace).cloned().unwrap_or_default();
                apply_namespace(&mut other, namespace, &local_functions, &visible_functions);
                if let Statement::Function(function) = &other {
                    if let Some(previous) = function_origins.get(&function.name) {
                        let previous = previous.strip_prefix(root).unwrap_or(previous).display();
                        let current = canonical.strip_prefix(root).unwrap_or(&canonical).display();
                        return Err(format!(
                            "duplicate function '{}' declared in '{}' and '{}'; use an import alias to give modules separate namespaces",
                            function.name, previous, current
                        ));
                    }
                    function_origins.insert(function.name.clone(), canonical.clone());
                }
                output.push(other);
            }
        }
    }
    active.pop();
    loaded.insert(load_key);
    Ok(())
}

fn validate_import_path(path: &str) -> Result<PathBuf, String> {
    let relative = Path::new(path);
    if path.trim().is_empty() || relative.is_absolute() {
        return Err(format!(
            "import path '{path}' must be relative and cannot contain '..'"
        ));
    }

    // Allow the common './module' spelling while rejecting parent traversal,
    // absolute paths, platform prefixes and paths that normalize to nothing.
    let mut normalized = PathBuf::new();
    for part in relative.components() {
        match part {
            Component::CurDir => {}
            Component::Normal(value) => normalized.push(value),
            _ => {
                return Err(format!(
                    "import path '{path}' must be relative and cannot contain '..'"
                ));
            }
        }
    }
    if normalized.as_os_str().is_empty() {
        return Err(format!("import path '{path}' must identify a file or module folder"));
    }
    Ok(normalized)
}

fn private_symbol(path: &Path, namespace: &str, name: &str) -> String {
    // NUL cannot be written in CS source identifiers, so private functions
    // remain callable by code in their own module but cannot be named externally.
    format!("\0cs-private:{}:{}:{}", path.display(), namespace, name)
}

fn visit_selective(
    path: &Path,
    root: &Path,
    namespace: &str,
    names: &[String],
    loaded: &mut HashSet<(PathBuf, String)>,
    active: &mut Vec<PathBuf>,
    function_origins: &mut HashMap<String, PathBuf>,
    namespace_functions: &mut HashMap<String, HashSet<String>>,
    output: &mut Program,
) -> Result<(), String> {
    let canonical = fs::canonicalize(path)
        .map_err(|error| format!("cannot resolve imported module '{}': {error}", path.display()))?;
    if !canonical.starts_with(root) {
        return Err("selective import resolves outside the allowed source folder".into());
    }
    if canonical.extension().and_then(|value| value.to_str()) != Some("cs") {
        return Err(format!("import '{}' must use the .cs extension", canonical.display()));
    }

    let source = fs::read_to_string(&canonical)
        .map_err(|error| format!("cannot read '{}': {error}", canonical.display()))?;
    let tokens = lexer::lex(&source)
        .map_err(|error| format!("{}: {error}", canonical.display()))?;
    let declarations = parser::parse(tokens)
        .map_err(|error| format!("{}: {error}", canonical.display()))?;

    let functions = declarations.iter().filter_map(|statement| {
        if let Statement::Function(function) = statement {
            Some((function.name.as_str(), function.is_public))
        } else {
            None
        }
    }).collect::<HashMap<_, _>>();

    let selections = names.iter().map(|entry| {
        let (source, local) = entry.split_once(" as ").unwrap_or((entry.as_str(), entry.as_str()));
        (source.to_owned(), local.to_owned())
    }).collect::<Vec<_>>();

    for (source_name, local_name) in &selections {
        match functions.get(source_name.as_str()) {
            Some(true) => {}
            Some(false) => {
                return Err(format!(
                    "function '{source_name}' is private and cannot be imported selectively as '{local_name}' from '{}'",
                    canonical.display()
                ));
            }
            None => {
                return Err(format!(
                    "module '{}' does not export a function named '{source_name}'",
                    canonical.display()
                ));
            }
        }
    }

    // Load the module into an internal namespace first. Its private helpers
    // and internal calls stay available to exported functions; only selected
    // public names are copied into the caller namespace.
    let module_namespace = format!("\0cs-selective:{}:{}", namespace, canonical.display());
    visit(
        &canonical, root, &module_namespace, loaded, active,
        function_origins, namespace_functions, output,
    )?;

    for (source_name, local_name) in &selections {
        let internal_name = qualify(&module_namespace, source_name);
        let mut exported = output.iter().find_map(|statement| match statement {
            Statement::Function(function) if function.name == internal_name => Some(function.clone()),
            _ => None,
        }).ok_or_else(|| format!(
            "function '{source_name}' could not be loaded from '{}'",
            canonical.display()
        ))?;

        let visible_name = qualify(namespace, local_name);
        if let Some(previous) = function_origins.get(&visible_name) {
            let previous = previous.strip_prefix(root).unwrap_or(previous).display();
            let current = canonical.strip_prefix(root).unwrap_or(&canonical).display();
            return Err(format!(
                "selective import '{source_name} as {local_name}' conflicts with a function already declared in '{}' (module '{}')",
                previous, current
            ));
        }
        exported.name = visible_name.clone();
        function_origins.insert(visible_name, canonical.clone());
        namespace_functions.entry(namespace.to_owned())
            .or_default()
            .insert(local_name.clone());
        output.push(Statement::Function(exported));
    }
    Ok(())
}

fn qualify(namespace: &str, name: &str) -> String {
    if namespace.is_empty() {
        name.to_owned()
    } else {
        format!("{namespace}.{name}")
    }
}

fn apply_namespace(
    statement: &mut Statement,
    namespace: &str,
    local_functions: &HashMap<String, String>,
    namespace_functions: &HashSet<String>,
) {
    match statement {
        Statement::Function(function) => {
            if let Some(resolved) = local_functions.get(&function.name) {
                function.name = resolved.clone();
            }
            apply_namespace_block(&mut function.body, namespace, local_functions, namespace_functions);
        }
        Statement::Assign { value, .. } | Statement::Print(value)
        | Statement::Return(value) | Statement::Throw(value)
        | Statement::Expression(value) => apply_namespace_expr(value, namespace, local_functions, namespace_functions),
        Statement::IndexAssign { index, value, .. } => {
            apply_namespace_expr(index, namespace, local_functions, namespace_functions);
            apply_namespace_expr(value, namespace, local_functions, namespace_functions);
        }
        Statement::TryCatch { body, catch_body, finally_body, .. } => {
            apply_namespace_block(body, namespace, local_functions, namespace_functions);
            apply_namespace_block(catch_body, namespace, local_functions, namespace_functions);
            if let Some(finally_body) = finally_body {
                apply_namespace_block(finally_body, namespace, local_functions, namespace_functions);
            }
        }
        Statement::If { condition, then_body, else_body } => {
            apply_namespace_expr(condition, namespace, local_functions, namespace_functions);
            apply_namespace_block(then_body, namespace, local_functions, namespace_functions);
            apply_namespace_block(else_body, namespace, local_functions, namespace_functions);
        }
        Statement::While { condition, body } => {
            apply_namespace_expr(condition, namespace, local_functions, namespace_functions);
            apply_namespace_block(body, namespace, local_functions, namespace_functions);
        }
        Statement::For { end, body, .. } => {
            apply_namespace_expr(end, namespace, local_functions, namespace_functions);
            apply_namespace_block(body, namespace, local_functions, namespace_functions);
        }
        Statement::Import(_) | Statement::ImportAs { .. } | Statement::ImportNames { .. }
        | Statement::Break | Statement::Continue => {}
    }
}

fn apply_namespace_block(
    statements: &mut [Statement],
    namespace: &str,
    local_functions: &HashMap<String, String>,
    namespace_functions: &HashSet<String>,
) {
    for statement in statements {
        apply_namespace(statement, namespace, local_functions, namespace_functions);
    }
}

fn apply_namespace_expr(
    expression: &mut Expr,
    namespace: &str,
    local_functions: &HashMap<String, String>,
    namespace_functions: &HashSet<String>,
) {
    match expression {
        Expr::Variable(name) => {
            if let Some(resolved) = local_functions.get(name) {
                *name = resolved.clone();
            } else if !namespace.is_empty() && (namespace_functions.contains(name) || name.contains('.')) {
                *name = qualify(namespace, name);
            }
        }
        Expr::Array(items) => {
            for item in items { apply_namespace_expr(item, namespace, local_functions, namespace_functions); }
        }
        Expr::Map(entries) => {
            for (key, value) in entries {
                apply_namespace_expr(key, namespace, local_functions, namespace_functions);
                apply_namespace_expr(value, namespace, local_functions, namespace_functions);
            }
        }
        Expr::Index(collection, index) => {
            apply_namespace_expr(collection, namespace, local_functions, namespace_functions);
            apply_namespace_expr(index, namespace, local_functions, namespace_functions);
        }
        Expr::Unary(_, value) => apply_namespace_expr(value, namespace, local_functions, namespace_functions),
        Expr::Binary(left, _, right) => {
            apply_namespace_expr(left, namespace, local_functions, namespace_functions);
            apply_namespace_expr(right, namespace, local_functions, namespace_functions);
        }
        Expr::Call(name, arguments) => {
            if let Some(resolved) = local_functions.get(name) {
                *name = resolved.clone();
            } else if !namespace.is_empty() && (namespace_functions.contains(name) || name.contains('.')) {
                *name = qualify(namespace, name);
            }
            for argument in arguments {
                apply_namespace_expr(argument, namespace, local_functions, namespace_functions);
            }
        }
        Expr::Invoke(callee, arguments) => {
            apply_namespace_expr(callee, namespace, local_functions, namespace_functions);
            for argument in arguments {
                apply_namespace_expr(argument, namespace, local_functions, namespace_functions);
            }
        }
        Expr::Lambda(_, body) => apply_namespace_expr(body, namespace, local_functions, namespace_functions),
        Expr::Number(_) | Expr::Decimal(_) | Expr::String(_) | Expr::Bool(_) | Expr::Null => {}
    }
}

fn resolve_import(parent: &Path, relative: &Path) -> Result<PathBuf, String> {
    match relative.extension().and_then(|value| value.to_str()) {
        Some("cs") => Ok(parent.join(relative)),
        Some(extension) => Err(format!(
            "import '{}' has unsupported extension '.{extension}'; use .cs or omit the extension",
            relative.display()
        )),
        None => {
            // A sibling file wins when both "name.cs" and "name/mod.cs"
            // exist. Otherwise a directory can act as a module through mod.cs.
            let file_module = parent.join(relative).with_extension("cs");
            if file_module.is_file() {
                return Ok(file_module);
            }

            let directory_module = parent.join(relative).join("mod.cs");
            if directory_module.is_file() {
                return Ok(directory_module);
            }

            // Preserve the familiar "cannot resolve imported file" error path.
            Ok(file_module)
        }
    }
}

pub(crate) fn reject_nested_imports(program: &[Statement], file: &Path) -> Result<(), String> {
    for statement in program {
        let nested_import = match statement {
            Statement::Import(_) | Statement::ImportAs { .. } | Statement::ImportNames { .. } => false,
            Statement::Function(function) => contains_import(&function.body),
            Statement::If { then_body, else_body, .. } => {
                contains_import(then_body) || contains_import(else_body)
            }
            Statement::While { body, .. } | Statement::For { body, .. } => contains_import(body),
            Statement::TryCatch { body, catch_body, finally_body, .. } =>
                contains_import(body)
                    || contains_import(catch_body)
                    || finally_body.as_ref().is_some_and(|block| contains_import(block)),
            _ => false,
        };
        if nested_import {
            return Err(format!("{}: imports are only allowed at the top level", file.display()));
        }
    }
    Ok(())
}

fn contains_import(statements: &[Statement]) -> bool {
    statements.iter().any(|statement| match statement {
        Statement::Import(_) | Statement::ImportAs { .. } | Statement::ImportNames { .. } => true,
        Statement::Function(function) => contains_import(&function.body),
        Statement::If { then_body, else_body, .. } =>
            contains_import(then_body) || contains_import(else_body),
        Statement::While { body, .. } | Statement::For { body, .. } => contains_import(body),
        Statement::TryCatch { body, catch_body, finally_body, .. } =>
                contains_import(body)
                    || contains_import(catch_body)
                    || finally_body.as_ref().is_some_and(|block| contains_import(block)),
        _ => false,
    })
}

#[cfg(test)]
mod tests {
    use super::load_within;
    use crate::{lexer, parser::{parse, Expr, Statement}, runtime, typecheck};
    use std::{
        fs,
        path::PathBuf,
        sync::atomic::{AtomicU64, Ordering},
        time::{SystemTime, UNIX_EPOCH},
    };

    static NEXT_TEMP_ID: AtomicU64 = AtomicU64::new(0);

    fn temp_root() -> PathBuf {
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let sequence = NEXT_TEMP_ID.fetch_add(1, Ordering::Relaxed);
        std::env::temp_dir().join(format!("cs-modules-{}-{nonce}-{sequence}", std::process::id()))
    }

    #[test]
    fn loads_relative_modules_once_and_preserves_declarations() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/math.cs"), "fn add(a: number, b: number) -> number {\n return a + b\n}\n").unwrap();
        fs::write(root.join("src/main.cs"), "import \"math.cs\"\nimport \"math.cs\"\nprint(add(20, 22))\n").unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        assert_eq!(program.iter().filter(|item| matches!(item, Statement::Function(_))).count(), 1);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_imports_nested_inside_try_catch_blocks() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/helper.cs"), "print(1)\n").unwrap();
        fs::write(root.join("src/main.cs"), "try {\n print(1)\n} catch error {\n import \"helper.cs\"\n}\n").unwrap();
        assert!(load_within(&root.join("src/main.cs"), &root).unwrap_err().contains("imports are only allowed at the top level"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_cyclic_and_outside_imports() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/a.cs"), "import \"b.cs\"\n").unwrap();
        fs::write(root.join("src/b.cs"), "import \"a.cs\"\n").unwrap();
        assert!(load_within(&root.join("src/a.cs"), &root).unwrap_err().contains("cyclic CS import"));

        fs::write(root.join("outside.cs"), "print(\"not allowed\")\n").unwrap();
        fs::write(root.join("src/main.cs"), "import \"../outside.cs\"\n").unwrap();
        assert!(load_within(&root.join("src/main.cs"), &root.join("src")).unwrap_err().contains("must be relative"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_imports_inside_functions_and_blocks() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/helper.cs"), "fn helper() {\n return 1\n}\n").unwrap();
        fs::write(root.join("src/main.cs"), "fn lazy() {\n import \"helper.cs\"\n}\n").unwrap();
        assert!(load_within(&root.join("src/main.cs"), &root).unwrap_err().contains("top level"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_duplicate_function_names_across_imported_modules() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/first.cs"), "fn greet() {\n return 1\n}\n").unwrap();
        fs::write(root.join("src/second.cs"), "fn greet() {\n return 2\n}\n").unwrap();
        fs::write(root.join("src/main.cs"), "import \"first\"\nimport \"second\"\n").unwrap();

        let error = load_within(&root.join("src/main.cs"), &root).unwrap_err();
        assert!(error.contains("duplicate function 'greet'"));
        assert!(error.contains("first.cs"));
        assert!(error.contains("second.cs"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn resolves_extensionless_nested_module_imports() {
        let root = temp_root();
        fs::create_dir_all(root.join("src/math")).unwrap();
        fs::write(
            root.join("src/math/operations.cs"),
            "fn add(a: number, b: number) -> number {\n return a + b\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/main.cs"),
            "import \"math/operations\"\nprint(add(20, 22))\n",
        ).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        assert_eq!(
            program.iter().filter(|item| matches!(item, Statement::Function(_))).count(),
            1
        );
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn resolves_directory_modules_and_nested_relative_alias_imports() {
        let root = temp_root();
        fs::create_dir_all(root.join("src/math/operations")).unwrap();

        fs::write(
            root.join("src/math/operations/mod.cs"),
            "fn times_two(value: number) -> number {\n return value * 2\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/math/mod.cs"),
            "import \"./operations\" as operations\nfn double(value: number) -> number {\n return operations.times_two(value)\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/main.cs"),
            "import \"./math\" as math\nprint(math.double(21))\n",
        ).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        typecheck::check(&program).unwrap();
        assert_eq!(runtime::run(&program).unwrap(), vec!["42"]);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn prefers_file_modules_when_file_and_directory_share_a_name() {
        let root = temp_root();
        fs::create_dir_all(root.join("src/tools")).unwrap();
        fs::write(
            root.join("src/tools.cs"),
            "fn selected() -> number {\n return 1\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/tools/mod.cs"),
            "fn selected() -> number {\n return 2\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/main.cs"),
            "import \"tools\"\nprint(selected())\n",
        ).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        assert_eq!(runtime::run(&program).unwrap(), vec!["1"]);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn selective_imports_expose_only_requested_public_functions() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/math.cs"), r#"
public fn add(a: number, b: number) -> number {
    return a + b
}
private fn twice(value: number) -> number {
    return value * 2
}
public fn double(value: number) -> number {
    return twice(value)
}
public fn subtract(a: number, b: number) -> number {
    return a - b
}
"#).unwrap();
        fs::write(root.join("src/main.cs"), r#"
import { add, double } from "math"
print(add(20, 22))
print(double(21))
"#).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        typecheck::check(&program).unwrap();
        assert!(!program.iter().any(|statement| matches!(
            statement,
            Statement::Function(function) if function.name == "subtract"
        )));
        assert_eq!(runtime::run(&program).unwrap(), vec!["42", "42"]);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn selective_imports_are_visible_inside_aliased_parent_modules() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/math_api.cs"), r#"
public fn add(a: number, b: number) -> number {
    return a + b
}
"#).unwrap();
        fs::write(root.join("src/bundle.cs"), r#"
import { add } from "math_api"
public fn answer() -> number {
    return add(20, 22)
}
"#).unwrap();
        fs::write(root.join("src/main.cs"), r#"
import "bundle" as bundle
print(bundle.answer())
"#).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        typecheck::check(&program).unwrap();
        assert_eq!(runtime::run(&program).unwrap(), vec!["42"]);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn allows_selective_imports_from_the_same_module_in_separate_statements() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/math.cs"), r#"
public fn add(a: number, b: number) -> number {
    return a + b
}
public fn double(value: number) -> number {
    return value * 2
}
public fn subtract(a: number, b: number) -> number {
    return a - b
}
"#).unwrap();
        fs::write(root.join("src/main.cs"), r#"
import { add } from "math"
import { double } from "math"
print(add(20, 22))
print(double(21))
"#).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        typecheck::check(&program).unwrap();
        assert_eq!(runtime::run(&program).unwrap(), vec!["42", "42"]);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_public_functions_that_were_not_selected() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/math.cs"), r#"
public fn add(a: number, b: number) -> number {
    return a + b
}
public fn subtract(a: number, b: number) -> number {
    return a - b
}
"#).unwrap();
        fs::write(root.join("src/main.cs"), r#"
import { add } from "math"
print(subtract(22, 20))
"#).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        let error = typecheck::check(&program).unwrap_err();
        assert!(error.contains("undefined function 'subtract'"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_selective_imports_of_private_functions() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/library.cs"), r#"
private fn secret() -> number {
    return 42
}
public fn visible() -> number {
    return secret()
}
"#).unwrap();
        fs::write(root.join("src/main.cs"), r#"
import { secret } from "library"
print(secret())
"#).unwrap();

        let error = load_within(&root.join("src/main.cs"), &root).unwrap_err();
        assert!(error.contains("function 'secret' is private"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn private_helpers_work_inside_aliased_modules_but_are_not_exposed() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/library.cs"), r#"
private fn secret() -> number {
    return 42
}
public fn visible() -> number {
    return secret()
}
"#).unwrap();
        fs::write(root.join("src/main.cs"), r#"
import "library" as lib
print(lib.visible())
"#).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        typecheck::check(&program).unwrap();
        assert_eq!(runtime::run(&program).unwrap(), vec!["42"]);

        fs::write(root.join("src/main.cs"), r#"
import "library" as lib
print(lib.secret())
"#).unwrap();
        let hidden_call = load_within(&root.join("src/main.cs"), &root).unwrap();
        assert!(typecheck::check(&hidden_call).unwrap_err().contains("undefined function 'lib.secret'"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn aliases_namespace_declarations_and_internal_function_calls() {
        let root = temp_root();
        fs::create_dir_all(root.join("src/math")).unwrap();
        fs::write(
            root.join("src/math/helpers.cs"),
            "fn add(a: number, b: number) -> number {\n return a + b\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/math.cs"),
            "import \"math/helpers\"\nfn double(value: number) -> number {\n return add(value, value)\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/main.cs"),
            "import \"math\" as mate\nimport \"math\" as calculo\nprint(mate.double(21))\nprint(calculo.double(21))\n",
        ).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        assert!(program.iter().any(|statement| matches!(statement, Statement::Function(function) if function.name == "mate.add")));
        assert!(program.iter().any(|statement| matches!(statement, Statement::Function(function) if function.name == "mate.double")));
        assert!(program.iter().any(|statement| matches!(statement, Statement::Print(Expr::Call(name, _)) if name == "mate.double")));
        let double = program.iter().find_map(|statement| match statement {
            Statement::Function(function) if function.name == "mate.double" => Some(function),
            _ => None,
        }).unwrap();
        assert!(double.body.iter().any(|statement| matches!(statement,
            Statement::Return(Expr::Call(name, _)) if name == "mate.add")));
        assert!(program.iter().any(|statement| matches!(statement, Statement::Function(function) if function.name == "calculo.double")));
        typecheck::check(&program).unwrap();
        assert_eq!(runtime::run(&program).unwrap(), vec!["42", "42"]);
        fs::remove_dir_all(root).unwrap();
    }
    #[test]
    fn selective_import_aliases_rename_only_the_consumer_symbol() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/math.cs"), r#"
private fn twice(value: number) -> number { return value * 2 }
public fn add(a: number, b: number) -> number { return a + b }
public fn double(value: number) -> number { return twice(value) }
"#).unwrap();
        fs::write(root.join("src/main.cs"), r#"
import { add as sumar, double as duplicar } from "math"
print(sumar(20, 22))
print(duplicar(21))
"#).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        typecheck::check(&program).unwrap();
        assert_eq!(runtime::run(&program).unwrap(), vec!["42", "42"]);

        fs::write(root.join("src/main.cs"), r#"
import { add as sumar } from "math"
print(add(20, 22))
"#).unwrap();
        let hidden_original_name = load_within(&root.join("src/main.cs"), &root).unwrap();
        assert!(typecheck::check(&hidden_original_name).unwrap_err().contains("undefined function 'add'"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn selective_import_aliases_work_inside_aliased_parent_modules() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/math.cs"), "public fn add(a: number, b: number) -> number { return a + b }\n").unwrap();
        fs::write(root.join("src/facade.cs"), r#"
import { add as sum } from "math"
public fn answer() -> number { return sum(20, 22) }
"#).unwrap();
        fs::write(root.join("src/main.cs"), "import \"facade\" as api\nprint(api.answer())\n").unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        typecheck::check(&program).unwrap();
        assert_eq!(runtime::run(&program).unwrap(), vec!["42"]);
        fs::remove_dir_all(root).unwrap();
    }


}
