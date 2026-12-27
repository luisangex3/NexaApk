use std::{
    collections::{HashMap, HashSet},
    fs,
    path::{Component, Path, PathBuf},
};

use crate::{lexer, parser::{self, Program, Statement}};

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
    let mut output = Vec::new();
    let mut function_origins = HashMap::new();
    visit(&entry, &root, &mut loaded, &mut active, &mut function_origins, &mut output)?;
    Ok(output)
}

fn visit(
    path: &Path,
    root: &Path,
    loaded: &mut HashSet<PathBuf>,
    active: &mut Vec<PathBuf>,
    function_origins: &mut HashMap<String, PathBuf>,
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
    if loaded.contains(&canonical) {
        return Ok(());
    }

    let source = fs::read_to_string(&canonical)
        .map_err(|error| format!("cannot read '{}': {error}", canonical.display()))?;
    let tokens = lexer::lex(&source)
        .map_err(|error| format!("{}: {error}", canonical.display()))?;
    let program = parser::parse(tokens)
        .map_err(|error| format!("{}: {error}", canonical.display()))?;
    reject_nested_imports(&program, &canonical)?;

    active.push(canonical.clone());
    for statement in program {
        match statement {
            Statement::Import(import_path) => {
                let relative = Path::new(&import_path);
                if relative.is_absolute() || relative.components().any(|part| {
                    !matches!(part, Component::Normal(_))
                }) {
                    active.pop();
                    return Err(format!("import path '{import_path}' must be relative"));
                }
                let parent = canonical.parent()
                    .ok_or_else(|| format!("cannot resolve import base for '{}'", canonical.display()))?;
                let imported = resolve_import(parent, relative)?;
                if let Err(error) = visit(&imported, root, loaded, active, function_origins, output) {
                    active.pop();
                    return Err(error);
                }
            }
            other => {
                if let Statement::Function(function) = &other {
                    if let Some(previous) = function_origins.get(&function.name) {
                        let previous = previous.strip_prefix(root).unwrap_or(previous).display();
                        let current = canonical.strip_prefix(root).unwrap_or(&canonical).display();
                        return Err(format!(
                            "duplicate function '{}' declared in '{}' and '{}'; use unique names until module aliases are supported",
                            function.name, previous, current
                        ));
                    }
                    function_origins.insert(function.name.clone(), canonical.clone());
                }
                output.push(other);
            },
        }
    }
    active.pop();
    loaded.insert(canonical);
    Ok(())
}


fn resolve_import(parent: &Path, relative: &Path) -> Result<PathBuf, String> {
    match relative.extension().and_then(|value| value.to_str()) {
        Some("cs") => Ok(parent.join(relative)),
        Some(extension) => Err(format!(
            "import '{}' has unsupported extension '.{extension}'; use .cs or omit the extension",
            relative.display()
        )),
        None => Ok(parent.join(relative).with_extension("cs")),
    }
}

fn reject_nested_imports(program: &[Statement], file: &Path) -> Result<(), String> {
    for statement in program {
        let nested_import = match statement {
            Statement::Import(_) => false,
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
        Statement::Import(_) => true,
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
    use crate::parser::Statement;
    use std::{fs, path::PathBuf, time::{SystemTime, UNIX_EPOCH}};

    fn temp_root() -> PathBuf {
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        std::env::temp_dir().join(format!("cs-modules-{}-{nonce}", std::process::id()))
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
        assert!(load_within(&root.join("src/main.cs"), &root.join("src")).unwrap_err().contains("top level"));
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

}
