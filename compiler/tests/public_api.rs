use cs_lang::{compile_file, compile_file_with_root, compile_source, run_source, CompilerStage, VERSION};
use std::{
    fs,
    path::PathBuf,
    time::{SystemTime, UNIX_EPOCH},
};

fn temp_root(label: &str) -> PathBuf {
    let nonce = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap()
        .as_nanos();
    let path = std::env::temp_dir().join(format!(
        "cs-public-api-{label}-{}-{nonce}",
        std::process::id()
    ));
    fs::create_dir_all(&path).unwrap();
    path
}

#[test]
fn published_surface_compiles_source_and_exposes_public_ir_types() {
    assert_eq!(VERSION, "0.8.23");
    let program = compile_source("mostrar 6 * 7").unwrap();
    assert!(matches!(
        &program.ir().statements[0],
        cs_lang::IrStatement::Print(cs_lang::IrExpr {
            kind: cs_lang::IrExprKind::Binary(_, cs_lang::BinaryOp::Multiply, _),
            ..
        })
    ));
    assert_eq!(program.run().unwrap(), vec!["42"]);
}

#[test]
fn public_file_api_resolves_modules_and_executes_the_same_program_as_the_cli() {
    let root = temp_root("module");
    let source = root.join("src");
    fs::create_dir_all(&source).unwrap();
    fs::write(
        source.join("math.cs"),
        "public fn add(a: number, b: number) -> number { return a + b }\n",
    )
    .unwrap();
    fs::write(
        source.join("main.cs"),
        "import { add as sumar } from \"math\"\nmostrar sumar(20, 22)\n",
    )
    .unwrap();

    let entry = source.join("main.cs");
    let compiled = compile_file(&entry).unwrap();
    assert_eq!(compiled.source_path(), Some(entry.as_path()));
    assert_eq!(compiled.run().unwrap(), vec!["42"]);

    fs::remove_dir_all(root).unwrap();
}

#[test]
fn public_file_api_enforces_an_explicit_source_root() {
    let root = temp_root("boundary");
    let project = root.join("project");
    let outside = root.join("outside.cs");
    fs::create_dir_all(&project).unwrap();
    fs::write(&outside, "mostrar 42\n").unwrap();
    fs::write(
        project.join("main.cs"),
        "import \"../outside\"\nmostrar 1\n",
    )
    .unwrap();

    let error = compile_file_with_root(project.join("main.cs"), &project).unwrap_err();
    assert_eq!(error.stage, CompilerStage::ModuleLoading);
    assert!(error.message.contains("cannot contain '..'"));

    fs::remove_dir_all(root).unwrap();
}

#[test]
fn source_helpers_reject_nested_imports_and_keep_diagnostics_categorized() {
    let error = compile_source("fn nested() {\n import \"not-allowed\"\n}").unwrap_err();
    assert_eq!(error.stage, CompilerStage::ModuleLoading);
    assert_eq!(run_source("mostrar 42").unwrap(), vec!["42"]);
}
