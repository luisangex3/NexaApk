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

fn canonical_command(command: &str) -> &str {
    match command {
        "nuevo" | "crear" => "new",
        "construir" => "build",
        "iniciar" | "servidor" => "dev",
        "ejecutar" => "run",
        "revisar" => "check",
        "intermedio" => "ir",
        "pagina" | "crear-web" => "build-web",
        "ayuda" | "help" | "--help" | "-h" => "help",
        "version" => "version",
        "aprender" => "learn",
        _ => command,
    }
}

fn usage() {
    eprintln!(
        "CS language toolchain 0.8.14\n\n\
         Uso recomendado:\n  cs ejecutar <archivo.cs> [argumentos...]\n  cs revisar <archivo.cs>\n  cs nuevo <carpeta>\n  cs construir [carpeta]\n  cs iniciar [carpeta]\n  cs pagina <archivo.cs> [salida.html]\n  cs intermedio <archivo.cs>\n  cs ayuda\n\n\
         cs aprender  muestra una lección rápida de CS\n\n\
         Comandos compatibles: run, check, new, build, dev, build-web, ir y --version"
    );
}

fn run_cli() -> Result<(), String> {
    let args: Vec<String> = env::args().collect();
    if args.len() == 2 && (args[1] == "--version" || args[1] == "-V" || args[1] == "version") {
        println!("cs 0.8.14 (simple Spanish CLI + beginner syntax)");
        return Ok(());
    }

    let raw_command = args.get(1).map(String::as_str).unwrap_or("");
    let command = canonical_command(raw_command);
    match command {
        "learn" => {
            println!("CS EN 1 MINUTO\\n\\n\\
                 dato nombre = \\"Ada\\"       # variable que puede cambiar\\n\\
                 fijo saludo = \\"Hola\\"     # constante\\n\\
                 funcion hablar(persona) {{\\n\\
                     mostrar saludo + \\" \\" + persona\\n\\
                 }}\\n\\
                 si nombre == \\"Ada\\" {{\\n\\
                     hablar(nombre)\\n\\
                 }}\\n\\n\\
                 Guarda el código en hola.cs y ejecuta: cs ejecutar hola.cs\\n\\
                 Comprueba errores con: cs revisar hola.cs\\n\\n\\
                 Aprende más: docs/GUIA_RAPIDA.md");
            Ok(())
        }
        "help" | "" => {
            usage();
            Ok(())
        }
        "new" => {
            if args.len() != 3 { usage(); return Err("uso: cs nuevo <carpeta>".into()); }
            project::init_project(&args[2])?;
            println!("CS Web: proyecto creado en {}", args[2]);
            println!("Siguiente paso: cd {} && cs construir && cs iniciar", args[2]);
            Ok(())
        }
        "build" => {
            if args.len() > 3 { usage(); return Err("uso: cs construir [carpeta]".into()); }
            let path = args.get(2).map(String::as_str).unwrap_or(".");
            let project = project::load_project(path)?;
            let index = project::build_project(&project)?;
            println!("CS Web: proyecto construido en {}", index.display());
            Ok(())
        }
        "dev" => {
            if args.len() > 3 { usage(); return Err("uso: cs iniciar [carpeta]".into()); }
            let path = args.get(2).map(String::as_str).unwrap_or(".");
            dev_server::serve(path)
        }
        "run" | "check" | "ir" | "build-web" => run_file_command(&args, command),
        _ => { usage(); Err(format!("comando desconocido '{raw_command}'")) }
    }
}

fn run_file_command(args: &[String], command: &str) -> Result<(), String> {
    if args.len() < 3 {
        return Err(format!("uso: cs {command} <archivo.cs>"));
    }
    if command == "run" {
        // Remaining arguments are passed to args(), argc() and arg(index).
    } else if command == "build-web" {
        if args.len() > 4 { return Err("uso: cs pagina <archivo.cs> [salida.html]".into()); }
        if args.len() == 4 && !args[3].ends_with(".html") {
            return Err("el archivo de salida debe usar la extensión .html".into());
        }
    } else if args.len() != 3 {
        return Err(format!("uso: cs {command} <archivo.cs>"));
    }
    let path = &args[2];
    if !path.ends_with(".cs") {
        return Err("los archivos fuente deben usar la extensión .cs".into());
    }
    let source = fs::read_to_string(path)
        .map_err(|error| format!("no se pudo leer el archivo '{path}': {error}"))?;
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
            println!("CS Web: página generada en {output}");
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

#[cfg(test)]
mod command_tests {
    use super::canonical_command;

    #[test]
    fn spanish_commands_map_to_existing_operations() {
        assert_eq!(canonical_command("ejecutar"), "run");
        assert_eq!(canonical_command("revisar"), "check");
        assert_eq!(canonical_command("nuevo"), "new");
        assert_eq!(canonical_command("crear"), "new");
        assert_eq!(canonical_command("construir"), "build");
        assert_eq!(canonical_command("iniciar"), "dev");
        assert_eq!(canonical_command("servidor"), "dev");
        assert_eq!(canonical_command("pagina"), "build-web");
        assert_eq!(canonical_command("intermedio"), "ir");
        assert_eq!(canonical_command("ayuda"), "help");
        assert_eq!(canonical_command("aprender"), "learn");
    }

    #[test]
    fn existing_commands_remain_unchanged() {
        assert_eq!(canonical_command("run"), "run");
        assert_eq!(canonical_command("check"), "check");
        assert_eq!(canonical_command("new"), "new");
        assert_eq!(canonical_command("build"), "build");
        assert_eq!(canonical_command("dev"), "dev");
        assert_eq!(canonical_command("build-web"), "build-web");
        assert_eq!(canonical_command("ir"), "ir");
    }
}
