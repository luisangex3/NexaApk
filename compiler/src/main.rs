mod lexer;
mod parser;
mod runtime;

use std::{env, fs, process};

fn usage() {
    eprintln!(
        "CS language toolchain 0.2.0\n\n\
         Usage:\n  cs run <file.cs>\n  cs check <file.cs>\n  cs --version"
    );
}

fn main() {
    let args: Vec<String> = env::args().collect();
    if args.len() == 2 && (args[1] == "--version" || args[1] == "-V") {
        println!("cs 0.2.0 (interpreter prototype)");
        return;
    }
    if args.len() != 3 {
        usage();
        process::exit(2);
    }

    let command = &args[1];
    let path = &args[2];
    if !path.ends_with(".cs") {
        eprintln!("CS error: source files must use the .cs extension");
        process::exit(2);
    }

    let source = match fs::read_to_string(path) {
        Ok(text) => text,
        Err(error) => {
            eprintln!("CS error: cannot read '{path}': {error}");
            process::exit(1);
        }
    };

    let tokens = match lexer::lex(&source) {
        Ok(tokens) => tokens,
        Err(error) => {
            eprintln!("{path}: {error}");
            process::exit(1);
        }
    };
    let program = match parser::parse(tokens) {
        Ok(program) => program,
        Err(error) => {
            eprintln!("{path}: {error}");
            process::exit(1);
        }
    };

    match command.as_str() {
        "check" => println!("CS: {path} is valid"),
        "run" => match runtime::run(&program) {
            Ok(lines) => for line in lines { println!("{line}"); },
            Err(error) => {
                eprintln!("{path}: runtime error: {error}");
                process::exit(1);
            }
        },
        _ => {
            usage();
            process::exit(2);
        }
    }
}
