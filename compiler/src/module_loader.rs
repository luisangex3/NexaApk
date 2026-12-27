use std::{
    collections::HashSet,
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
    visit(&entry, &root, &mut loaded, &mut active, &mut output)?;
    Ok(output)
}

fn visit(
    path: &Path,
    root: &Path,
    loaded: &mut HashSet<PathBuf>,
    active: &mut Vec<PathBuf>,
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
                let imported = match resolve_import(&import_path, &canonical, root) {
                    Ok(path) => path,
                    Err(error) => {
                        active.pop();
                        return Err(error);
                    }
                };
                if let Err(error) = visit(&imported, root, loaded, active, output) {
                    active.pop();
                    return Err(error);
                }
            }
            other => output.push(other),
        }
    }
    active.pop();
    loaded.insert(canonical);
    Ok(())
}

/// Resolve an import relative to the file that declares it.
///
/// Supported forms:
/// - "math.cs" and "./math.cs" for explicit source files.
/// - "math" for math.cs, math/mod.cs, or math/main.cs.
///
/// Parent traversal and absolute paths are rejected before touching the filesystem.
/// Every candidate is canonicalized and checked against the project source root.
fn resolve_import(import_path: &str, importing_file: &Path, root: &Path) -> Result<PathBuf, String> {
    let relative = Path::new(import_path);
    if relative.is_absolute() || relative.components().any(|part| {
        matches!(part, Component::ParentDir | Component::RootDir | Component::Prefix(_))
    }) {
        return Err(format!(
            "import path '{import_path}' must be relative and cannot contain '..'"
        ));
    }

    // A leading './' is harmless and is normalized away. Keeping only normal
    // components also prevents an empty or current-directory-only import.
    let normalized = relative.components().filter_map(|part| match part {
        Component::CurDir => None,
        Component::Normal(value) => Some(value),
        _ => None,
    }).collect::<PathBuf>();
    if normalized.as_os_str().is_empty() {
        return Err(format!("import path '{import_path}' does not name a module"));
    }

    let candidates = match normalized.extension() {
        Some(extension) if extension == "cs" => vec![normalized],
        Some(_) => {
            return Err(format!("import '{import_path}' must use the .cs extension"));
        }
        None => {
            let mut source_file = normalized.clone();
            source_file.set_extension("cs");
            vec![
                source_file,
                normalized.join("mod.cs"),
                normalized.join("main.cs"),
            ]
        }
    };

    let parent = importing_file.parent()
        .ok_or_else(|| format!("cannot resolve import base for '{}'", importing_file.display()))?;
    let tried = candidates.iter()
        .map(|candidate| parent.join(candidate).display().to_string())
        .collect::<Vec<_>>()
        .join(", ");

    let mut matches = Vec::new();
    let mut seen = HashSet::new();
    for candidate in candidates {
        let candidate_path = parent.join(candidate);
        let Ok(canonical) = fs::canonicalize(&candidate_path) else {
            continue;
        };
        if !canonical.is_file() {
            continue;
        }
        if !canonical.starts_with(root) {
            return Err(format!(
                "import '{}' resolves outside the allowed source folder",
                candidate_path.display()
            ));
        }
        if canonical.extension().and_then(|value| value.to_str()) != Some("cs") {
            return Err(format!(
                "import '{import_path}' must resolve to a .cs source file"
            ));
        }
        if seen.insert(canonical.clone()) {
            matches.push(canonical);
        }
    }

    match matches.len() {
        0 => Err(format!(
            "cannot resolve import '{import_path}' (tried: {tried})"
        )),
        1 => Ok(matches.remove(0)),
        _ => {
            let found = matches.iter()
                .map(|path| path.strip_prefix(root).unwrap_or(path).display().to_string())
                .collect::<Vec<_>>()
                .join(", ");
            Err(format!(
                "ambiguous import '{import_path}': found {found}; use an explicit .cs path"
            ))
        }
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
    fn resolves_dot_relative_and_extensionless_file_imports() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(
            root.join("src/math.cs"),
            "fn add(a: number, b: number) -> number {\n return a + b\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/main.cs"),
            "import \"./math.cs\"\nimport \"math\"\n",
        ).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        assert_eq!(
            program.iter().filter(|item| matches!(item, Statement::Function(_))).count(),
            1
        );
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn resolves_module_directories_with_mod_or_main_entry_files() {
        let root = temp_root();
        fs::create_dir_all(root.join("src/strings")).unwrap();
        fs::create_dir_all(root.join("src/config")).unwrap();
        fs::write(
            root.join("src/strings/mod.cs"),
            "fn normalize(value: string) -> string {\n return trim(value)\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/config/main.cs"),
            "fn configure() {\n return true\n}\n",
        ).unwrap();
        fs::write(
            root.join("src/main.cs"),
            "import \"strings\"\nimport \"config\"\n",
        ).unwrap();

        let program = load_within(&root.join("src/main.cs"), &root).unwrap();
        assert_eq!(
            program.iter().filter(|item| matches!(item, Statement::Function(_))).count(),
            2
        );
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_ambiguous_extensionless_imports() {
        let root = temp_root();
        fs::create_dir_all(root.join("src/math")).unwrap();
        fs::write(root.join("src/math.cs"), "fn from_file() {\n return 1\n}\n").unwrap();
        fs::write(root.join("src/math/mod.cs"), "fn from_module() {\n return 2\n}\n").unwrap();
        fs::write(root.join("src/main.cs"), "import \"math\"\n").unwrap();

        let error = load_within(&root.join("src/main.cs"), &root).unwrap_err();
        assert!(error.contains("ambiguous import"));
        assert!(error.contains("math.cs"));
        assert!(error.contains("math/mod.cs"));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn rejects_non_cs_extensionless_module_paths() {
        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("src/helper.txt"), "not CS").unwrap();
        fs::write(root.join("src/main.cs"), "import \"helper.txt\"\n").unwrap();

        let error = load_within(&root.join("src/main.cs"), &root).unwrap_err();
        assert!(error.contains("must use the .cs extension"));
        fs::remove_dir_all(root).unwrap();
    }

    #[cfg(unix)]
    #[test]
    fn rejects_symlink_imports_that_escape_the_source_root() {
        use std::os::unix::fs::symlink;

        let root = temp_root();
        fs::create_dir_all(root.join("src")).unwrap();
        fs::write(root.join("outside.cs"), "fn secret() {\n return 1\n}\n").unwrap();
        symlink(root.join("outside.cs"), root.join("src/escape.cs")).unwrap();
        fs::write(root.join("src/main.cs"), "import \"escape.cs\"\n").unwrap();

        let error = load_within(&root.join("src/main.cs"), &root.join("src")).unwrap_err();
        assert!(error.contains("resolves outside the allowed source folder"));
        fs::remove_dir_all(root).unwrap();
    }

}
