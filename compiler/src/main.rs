mod diagnostics;
mod lexer;
mod parser;
mod runtime;
mod project;
mod dev_server;
mod typecheck;
#[allow(dead_code)]
mod ir;
mod module_loader;

use std::{env, fs, process};

fn usage() {
    eprintln!(
        "CS language toolchain 0.8.13\n\n\
         Usage:\n  cs run <file.cs> [args...]\n  cs check <file.cs>\n  cs ir <file.cs>\n  cs build-web <file.cs> [output.html]\n  cs new <project-folder>\n  cs build [project-folder]\n  cs dev [project-folder]\n  cs --version"
    );
}

fn run_cli() -> Result<(), String> {
    let args: Vec<String> = env::args().collect();
    if args.len() == 2 && (args[1] == "--version" || args[1] == "-V") {
        println!("cs 0.8.13 (safe module resolution + callbacks + standard libraries)");
        return Ok(());
    }

    let command = args.get(1).map(String::as_str).unwrap_or("");
    match command {
        "new" => {
            if args.len() != 3 { usage(); return Err("expected: cs new <project-folder>".into()); }
            project::init_project(&args[2])?;
            println!("CS Web: created project {}", args[2]);
            println!("Next: cd {} && cs build && cs dev", args[2]);
            Ok(())
        }
        "build" => {
            if args.len() > 3 { usage(); return Err("expected: cs build [project-folder]".into()); }
            let path = args.get(2).map(String::as_str).unwrap_or(".");
            let project = project::load_project(path)?;
            let index = project::build_project(&project)?;
            println!("CS Web: built {}", index.display());
            Ok(())
        }
        "dev" => {
            if args.len() > 3 { usage(); return Err("expected: cs dev [project-folder]".into()); }
            let path = args.get(2).map(String::as_str).unwrap_or(".");
            dev_server::serve(path)
        }
        "run" | "check" | "ir" | "build-web" => run_file_command(&args, command),
        _ => { usage(); Err(format!("unknown command '{command}'")) }
    }
}

fn run_file_command(args: &[String], command: &str) -> Result<(), String> {
    if args.len() < 3 {
        return Err(format!("expected: cs {command} <file.cs>"));
    }
    if command == "run" {
        // Remaining arguments are passed to args(), argc() and arg(index).
    } else if command == "build-web" {
        if args.len() > 4 { return Err("expected: cs build-web <file.cs> [output.html]".into()); }
        if args.len() == 4 && !args[3].ends_with(".html") {
            return Err("web output files must use the .html extension".into());
        }
    } else if args.len() != 3 {
        return Err(format!("expected: cs {command} <file.cs>"));
    }
    let path = &args[2];
    if !path.ends_with(".cs") {
        return Err("source files must use the .cs extension".into());
    }
    let source = fs::read_to_string(path)
        .map_err(|error| format!("cannot read source file '{path}': {error}"))?;
    let program = module_loader::load_entry(std::path::Path::new(path))
        .map_err(|error| diagnostics::with_source_context(&format!("{path}: {error}"), path, &source))?;
    typecheck::check(&program).map_err(|error| format!("{path}: {error}"))?;
    // Build the compiler-facing IR after semantic validation. Execution still
    // uses the interpreter until a native backend is implemented.
    let intermediate = ir::lower(&program)
        .map_err(|error| format!("{path}: IR lowering error: {error}"))?;

    match command {
        "check" => println!("CS: {path} is valid (types inferred)"),
        "ir" => println!("{intermediate:#?}"),
        "run" => {
            let workspace = env::current_dir()
                .map_err(|error| format!("cannot resolve current workspace: {error}"))?;
            let lines = runtime::run_in_workspace(&program, &workspace, &args[3..])
                .map_err(|error| format!("{path}: runtime error: {error}"))?;
            for line in lines { println!("{line}"); }
        }
        "build-web" => {
            let html = runtime::build_web(&program).map_err(|error| format!("{path}: web build error: {error}"))?;
            let output = args.get(3).cloned().unwrap_or_else(|| "dist/index.html".to_owned());
            if let Some(parent) = std::path::Path::new(&output).parent().filter(|p| !p.as_os_str().is_empty()) {
                fs::create_dir_all(parent).map_err(|error| format!("cannot create output directory: {error}"))?;
            }
            fs::write(&output, html).map_err(|error| format!("cannot write '{output}': {error}"))?;
            println!("CS Web: generated {output}");
        }
        _ => unreachable!(),
    }
    Ok(())
}

fn main() {
    if let Err(error) = run_cli() {
        eprintln!("{}", diagnostics::render(&error));
        process::exit(1);
    }
}
