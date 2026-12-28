# CS Rust Library API

**Status: first reusable library surface implemented in CS 0.8.23.**  
The API is available in the repository's Rust crate. It has not yet been published as a crates.io package.

## Use from another Rust project

Add the compiler folder as a local dependency:

```toml
[dependencies]
cs-lang = { path = "../NexaApk/compiler" }
```

The Rust crate name is `cs_lang`.

## Compile and run source text

```rust
use cs_lang::{compile_source, run_source};

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let output = run_source("mostrar 40 + 2")?;
    assert_eq!(output, vec!["42"]);

    let program = compile_source(
        "funcion doble(valor: number) -> number { retornar valor * 2 }\nmostrar doble(21)",
    )?;

    assert!(!program.ir().statements.is_empty());
    assert_eq!(program.run()?, vec!["42"]);
    Ok(())
}
```

## Compile a project with file imports

Use `compile_file` when the source uses `import`. It invokes the same safe module loader, type checker and IR lowering pipeline as the CLI:

```rust
use cs_lang::compile_file;

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let program = compile_file("src/main.cs")?;
    println!("{:#?}", program.ir());
    Ok(())
}
```

For a host that needs to set an explicit source boundary, use `compile_file_with_root(entry, root)`. Imports must stay inside the root enforced by the module loader.

## Run with an explicit workspace

```rust
use cs_lang::compile_file;
use std::path::Path;

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let program = compile_file("src/main.cs")?;
    let arguments = vec!["alpha".to_owned(), "beta".to_owned()];
    let output = program.run_in_workspace(Path::new("."), &arguments)?;
    for line in output {
        println!("{line}");
    }
    Ok(())
}
```

The explicit workspace is important because CS runtime file operations are restricted to the workspace. Hosts should choose the workspace deliberately and apply their own process/resource isolation when handling untrusted projects.

## Public surface

| API | Purpose |
|---|---|
| `VERSION` | Compiler version string |
| `compile_source(source)` | Compile source text without file imports |
| `compile_file(entry)` | Load imports and compile an entry file |
| `compile_file_with_root(entry, root)` | Compile while enforcing a source-root boundary |
| `run_source(source)` | Compile and execute source text |
| `run_file(entry, workspace, args)` | Compile and execute a project with explicit workspace |
| `CompiledProgram::ir()` | Inspect lowered IR |
| `CompiledProgram::run()` | Execute in the current working directory |
| `CompiledProgram::run_in_workspace(root, args)` | Execute with explicit workspace and CLI arguments |
| `CompiledProgram::build_web()` | Generate a standalone HTML document |
| `CompilerError::stage` | Identify the phase that returned an error |
| `CompilerError::message` | Human-readable diagnostic |

Compiler stages currently exposed are lexing, parsing, module loading, type checking, IR lowering, runtime and web build. Stable diagnostic codes, line/column structures and a capability manifest are not yet part of this first API and are planned separately.

## Compatibility and limitations

- The CLI now calls the same public library pipeline; there should not be a second compiler implementation.
- The returned IR is the existing initial IR, not a completed typed SSA or native-code backend.
- Runtime execution still uses the CS interpreter.
- `compile_source` intentionally rejects file imports; use `compile_file` for module projects.
- A compiled program is not a security sandbox. Do not run untrusted code in a public multi-tenant process; use a restricted worker/process/container with OS-level resource and filesystem controls.
- This crate is currently consumed from the repository or a local path dependency. A published package and semver compatibility policy are future work.
