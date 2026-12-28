# CS

**Simple to write. Powerful by design.**

CS is an experimental, general-purpose programming language focused on concise syntax and a practical path to high-performance software.

The first targets are websites and web applications, systems, bots, and network servers. Game development and mobile tooling are planned for later.

## Current status — 0.8.24 (embedded SQLite foundation)

The repository contains a Rust-based interpreter prototype with first-class arrays/maps, typed declarations and functions, local module imports, inferred type checking, an initial typed intermediate representation (IR), and a static website toolchain with project scaffolding, asset copying and a local development server.

Implemented:
- Variables, constants, integers, decimal numbers, strings, booleans and null
- Static type inference and pre-execution validation for known expression types
- Explicit variable, array, map, parameter and return type annotations
- Inferred return types for unannotated functions, including function call chains and recursive functions with concrete base cases
- Initial compiler IR lowering for expressions, collections, functions and control-flow statements
- Reusable Rust library API for compiling source text/projects, inspecting IR, running validated programs and building web output; the CLI uses this same library pipeline\n- Embedded SQLite Rust API with workspace-confined database files, parameterized queries, row results, transactions and in-memory databases
- Relative `.cs` imports with module aliases, selective imports with per-symbol `as` / `como` aliases, `public`/`private` functions, nested namespaces, `./` paths, directory modules (`mod.cs`), cycle detection and project-folder isolation
- Array and map literals, nested collections, indexed reads/writes, `for ... in` iteration and ascending/descending integer ranges
- Anonymous expression functions with lexical value capture, named function references and direct function-value calls
- Higher-order collection helpers: `map`, `filter`, `each` and `reduce` (English and Spanish aliases)
- Collection helpers: `len`, `append`, `get`, `set`, `remove`, `keys`, `values`, `contains`, `join`, `range`, `reverse`, `slice`, `sort`, `sum`, `average` and `unique`
- Text helpers: uppercase, lowercase, trimming, splitting, replacing and prefix/suffix checks (English and Spanish names)
- JSON parsing, compact serialization and pretty serialization
- Sandboxed UTF-8 file operations, directory management and command-line argument access
- Math helpers for absolute value, min/max, rounding, square roots, powers and range clamping
- Mixed integer/decimal arithmetic, fractional division, comparisons, functions, recursion, conditions, loops, `break`, `continue`, `try/catch/finally` and custom `throw` errors
- `cs ejecutar` (`run`), `cs revisar` (`check`) and `cs --version`
- Static HTML helpers, semantic elements and reusable components
- Safe helpers for links, images, stylesheets and scripts
- `cs new` creates a ready-to-edit website project
- `cs build` generates `dist/index.html` and copies `public/` assets
- `cs dev` serves the project on localhost and refreshes the browser when source/assets change
- Beginner-oriented error hints for common syntax, type, name, argument and runtime mistakes
- File/line/column diagnostics with source excerpts and caret markers for located lexer/parser errors
- Automated tests for language behavior, HTML generation, project building and path validation

**Important:** CS 0.8.23 is still an interpreter, not a native optimizing compiler. Explicit annotations are checked before execution; unannotated parameters remain dynamic (`any`), while custom function return types are inferred when their return paths provide enough information. Conflicting paths and unresolved recursive cycles remain dynamic. Generic collection annotations are supported for arrays and string-keyed maps. CS is not yet a full-stack web framework; native code generation (the IR is an early stage and not yet a complete typed SSA representation), HTTP APIs, async I/O, CS-language database syntax/runtime integration, HTTP APIs, async I/O and bot SDKs remain future work. AI-assisted project generation is documented as a future workflow in [the AI project-generation design](docs/AI_CODEGEN.md); it is not integrated yet. The broader platform plans are documented in [Platform Architecture](docs/PLATFORM_ARCHITECTURE.md), [CS Engine](docs/CS_ENGINE.md) and [CS AI API](docs/CS_AI_API.md).

## A first program

CS has one recommended beginner style. Use dato for variables, fijo for constants, funcion for functions and mostrar for output. Previous English and Spanish aliases remain supported for compatibility:

```cs
dato nombre = "Ada"

funcion saludar(persona: string) {
    mostrar "Hola, " + persona
}

saludar(nombre)
```

You can also write `say`, `show`, `print` or `imprimir`; output parentheses are optional. Control flow also supports `si`/`sino`, `mientras`, `para`/`en`, and `retornar`; logical operators can be written `y`, `o` and `no`. Values accept `verdadero`, `falso` and `nulo`, and `constante`/`importar` are aliases too. Existing code using `let`, `fn` and `print(...)` continues to work. Try `cs ejecutar examples/simple_style.cs` or `cs ejecutar examples/espanol.cs`.

## Quick start

Requires Rust stable.

```sh
cd compiler
cargo test
cargo run -- nuevo ../my-site
cargo run -- construir ../my-site
cargo run -- iniciar ../my-site
```

Then open `http://127.0.0.1:3000` in your browser. Press Ctrl+C to stop the development server.

## Project structure

```text
my-site/
├── cs.toml
├── src/
│   └── main.cs
├── public/
│   ├── styles/
│   │   └── site.css
│   └── images/
│       └── cs-mark.svg
└── dist/                 # generated output
    ├── index.html
    ├── styles/
    └── images/
```

The generated `cs.toml` contains project name, version, optional description, entry file, output folder, public asset folder and development server port. Set `version` using `MAJOR.MINOR.PATCH` (for example `1.2.0`). These fields describe the project; dependency installation is not implemented yet. Static files placed in `public/` are copied to the matching path inside `dist/`.

In CS, use `stylesheet("/styles/site.css")`, `script("/scripts/site.js")` and `img("/images/photo.webp", "Description")` to reference published assets.

## Commands

The recommended Spanish commands are `cs ejecutar`, `cs revisar`, `cs nuevo`, `cs construir`, `cs iniciar`, `cs pagina`, `cs intermedio` and `cs aprender`. The original English commands (`run`, `check`, `new`, `build`, `dev`, `build-web` and `ir`) remain available.

- `cs nuevo <folder>` (or `cs new`) — create a project template.
- `cs construir [folder]` (or `cs build`) — compile the configured entry file and copy static assets.
- `cs iniciar [folder]` (or `cs dev`) — build and serve the project at `127.0.0.1:<port>`; source and asset changes trigger rebuilds and browser refresh.
- `cs ejecutar <file.cs>` and `cs revisar <file.cs>` (or `run` / `check`) — run or validate a source file.
- `cs intermedio <file.cs>` (or `cs ir`) — validate and print the compiler's initial intermediate representation.
- `cs pagina <file.cs> [output.html]` (or `cs build-web`) — generate a standalone HTML document.
- `cs aprender` — show a one-minute beginner lesson directly in the terminal.

Start with [the beginner guide](docs/GUIA_RAPIDA.md). For the full reference, see [docs/LANGUAGE.md](docs/LANGUAGE.md), [the Rust Library API](docs/RUST_API.md), [CS Web](docs/CS_WEB.md), [Platform Architecture](docs/PLATFORM_ARCHITECTURE.md), [CS Engine](docs/CS_ENGINE.md), [CS AI API](docs/CS_AI_API.md), [the roadmap](docs/ROADMAP.md) and [AI code generation](docs/AI_CODEGEN.md).

## Performance roadmap

The current runtime is intentionally small and does not require an external hosted service for the local workflow. The first IR lowering pass is available through `cs ir`; complete semantic type propagation, native compilation, memory-safety rules and reproducible performance benchmarks are planned separately; CS is not yet being marketed as faster than Rust, C or Go.
