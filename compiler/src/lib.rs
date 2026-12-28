//! Public library interface for the CS compiler.
//!
//! The command-line program and future editor/AI integrations should call this
//! crate instead of maintaining separate parsing or build implementations.

pub mod diagnostics;
pub mod database;\npub mod dev_server;
mod ir;
mod lexer;
mod module_loader;
mod parser;
pub mod project;
mod runtime;
mod typecheck;

use std::{
    error::Error,
    fmt,
    path::{Path, PathBuf},
};

/// Current CS compiler version.
pub const VERSION: &str = "0.8.24";

/// The compiler phase that produced an error.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CompilerStage {
    Lexing,
    Parsing,
    ModuleLoading,
    TypeChecking,
    IrLowering,
    Runtime,
    WebBuild,
    Io,
}

/// A compiler or runtime error with a machine-readable stage.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct CompilerError {
    pub stage: CompilerStage,
    pub message: String,
}

impl CompilerError {
    fn new(stage: CompilerStage, message: impl Into<String>) -> Self {
        Self { stage, message: message.into() }
    }
}

impl fmt::Display for CompilerError {
    fn fmt(&self, formatter: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(formatter, "{}", self.message)
    }
}

impl Error for CompilerError {}

/// The compiler's current public intermediate representation.
pub use ir::{IrExpr, IrExprKind, IrFunction, IrProgram, IrStatement, IrType};
pub use parser::{BinaryOp, UnaryOp};

/// A fully loaded, type-checked project and its lowered IR.
///
/// Internal AST details remain private so the library can evolve without
/// exposing parser implementation types as a long-term public contract.
#[derive(Debug)]
pub struct CompiledProgram {
    program: parser::Program,
    ir: IrProgram,
    source_path: Option<PathBuf>,
}

impl CompiledProgram {
    /// Returns the lowered compiler IR.
    pub fn ir(&self) -> &IrProgram {
        &self.ir
    }

    /// Returns the entry source path when this project was loaded from disk.
    pub fn source_path(&self) -> Option<&Path> {
        self.source_path.as_deref()
    }

    /// Executes the program in the current working directory.
    pub fn run(&self) -> Result<Vec<String>, CompilerError> {
        runtime::run(&self.program)
            .map_err(|error| CompilerError::new(CompilerStage::Runtime, error))
    }

    /// Executes the program with an explicit workspace and command-line args.
    ///
    /// File access performed by CS runtime functions stays inside this
    /// workspace according to the runtime's path validation rules.
    pub fn run_in_workspace(
        &self,
        workspace: impl AsRef<Path>,
        arguments: &[String],
    ) -> Result<Vec<String>, CompilerError> {
        runtime::run_in_workspace(&self.program, workspace.as_ref(), arguments)
            .map_err(|error| CompilerError::new(CompilerStage::Runtime, error))
    }

    /// Builds a standalone HTML document from a CS web program.
    pub fn build_web(&self) -> Result<String, CompilerError> {
        runtime::build_web(&self.program)
            .map_err(|error| CompilerError::new(CompilerStage::WebBuild, error))
    }
}

/// Compiles source text that has no file imports.
///
/// For projects containing imports, use compile_file so module paths are
/// resolved relative to the entry file and constrained to its source folder.
pub fn compile_source(source: &str) -> Result<CompiledProgram, CompilerError> {
    let tokens = lexer::lex(source)
        .map_err(|error| CompilerError::new(CompilerStage::Lexing, error))?;
    let program = parser::parse(tokens)
        .map_err(|error| CompilerError::new(CompilerStage::Parsing, error))?;
    module_loader::reject_nested_imports(&program, Path::new("<source>"))
        .map_err(|error| CompilerError::new(CompilerStage::ModuleLoading, error))?;

    if program.iter().any(|statement| matches!(
        statement,
        parser::Statement::Import(_)
            | parser::Statement::ImportAs { .. }
            | parser::Statement::ImportNames { .. }
    )) {
        return Err(CompilerError::new(
            CompilerStage::ModuleLoading,
            "compile_source does not resolve file imports; use compile_file for projects with imports",
        ));
    }

    compile_program(program, None)
}

/// Loads and compiles a project from an entry .cs file.
///
/// Imports are resolved by the same safe module loader used by the CLI.
pub fn compile_file(path: impl AsRef<Path>) -> Result<CompiledProgram, CompilerError> {
    let path = path.as_ref();
    let program = module_loader::load_entry(path)
        .map_err(|error| CompilerError::new(CompilerStage::ModuleLoading, error))?;
    compile_program(program, Some(path.to_path_buf()))
}

/// Loads and compiles an entry file while restricting imports to root.
pub fn compile_file_with_root(
    entry: impl AsRef<Path>,
    root: impl AsRef<Path>,
) -> Result<CompiledProgram, CompilerError> {
    let entry = entry.as_ref();
    let program = module_loader::load_within(entry, root.as_ref())
        .map_err(|error| CompilerError::new(CompilerStage::ModuleLoading, error))?;
    compile_program(program, Some(entry.to_path_buf()))
}

/// Compiles and executes source text without file imports.
pub fn run_source(source: &str) -> Result<Vec<String>, CompilerError> {
    compile_source(source)?.run()
}

/// Compiles a project from disk and executes it with explicit workspace access.
pub fn run_file(
    entry: impl AsRef<Path>,
    workspace: impl AsRef<Path>,
    arguments: &[String],
) -> Result<Vec<String>, CompilerError> {
    compile_file(entry)?.run_in_workspace(workspace, arguments)
}

fn compile_program(
    program: parser::Program,
    source_path: Option<PathBuf>,
) -> Result<CompiledProgram, CompilerError> {
    typecheck::check(&program)
        .map_err(|error| CompilerError::new(CompilerStage::TypeChecking, error))?;
    let ir = ir::lower(&program)
        .map_err(|error| CompilerError::new(CompilerStage::IrLowering, error))?;
    Ok(CompiledProgram { program, ir, source_path })
}

#[cfg(test)]
mod public_api_tests {
    use super::{compile_source, run_source, CompilerStage};

    #[test]
    fn public_library_compiles_runs_and_exposes_ir() {
        let compiled = compile_source(
            "funcion sumar(a: number, b: number) -> number { retornar a + b }\nmostrar sumar(20, 22)",
        ).unwrap();

        assert_eq!(compiled.run().unwrap(), vec!["42"]);
        assert!(!compiled.ir().statements.is_empty());
        assert_eq!(compiled.source_path(), None);
    }

    #[test]
    fn public_library_reports_typed_errors_without_panicking() {
        let error = compile_source("mostrar true + 1").unwrap_err();
        assert_eq!(error.stage, CompilerStage::TypeChecking);
        assert!(error.message.contains("incompatible") || error.message.contains("cannot combine"));
    }

    #[test]
    fn public_run_source_helper_uses_the_same_compiler_pipeline() {
        assert_eq!(run_source("mostrar 40 + 2").unwrap(), vec!["42"]);
    }

    #[test]
    fn compile_source_rejects_unresolved_file_imports() {
        let error = compile_source("import \"math\"").unwrap_err();
        assert_eq!(error.stage, CompilerStage::ModuleLoading);
        assert!(error.message.contains("compile_file"));
    }
}
