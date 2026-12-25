# CS

**Simple to write. Powerful by design.**

CS is an experimental, general-purpose programming language focused on concise syntax and a practical path to high-performance software.

The first targets are websites and web applications, systems, bots, and network servers. Game development and mobile tooling are planned for later.

## Current status — 0.6.0

The repository contains a Rust-based interpreter prototype with first-class arrays/maps, inferred type checking and a static website toolchain with project scaffolding, asset copying and a local development server.

Implemented:
- Variables, constants, integers, strings, booleans and null
- Static type inference and pre-execution validation for known expression types
- Array and map literals, nested collections, indexed reads/writes and `for ... in` iteration
- Collection helpers: `len`, `append`, `get`, `set`, `remove`, `keys`, `values`, `contains`, `join` and `type`
- Arithmetic, comparisons, functions, recursion, conditions and loops
- `cs run`, `cs check` and `cs --version`
- Static HTML helpers, semantic elements and reusable components
- Safe helpers for links, images, stylesheets and scripts
- `cs new` creates a ready-to-edit website project
- `cs build` generates `dist/index.html` and copies `public/` assets
- `cs dev` serves the project on localhost and refreshes the browser when source/assets change
- Automated tests for language behavior, HTML generation, project building and path validation

**Important:** CS 0.6.0 is still a dynamically typed interpreter. The checker infers known types and rejects detectable mismatches, while function parameters remain dynamic until explicit parameter types are added. CS is not yet a native optimizing compiler or a full-stack web framework. LLVM code generation, HTTP APIs, async I/O, databases and bot SDKs remain future work.

## Quick start

Requires Rust stable.

```sh
cd compiler
cargo test
cargo run -- new ../my-site
cargo run -- build ../my-site
cargo run -- dev ../my-site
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

The generated `cs.toml` contains the project entry file, output folder, public asset folder and development server port. Static files placed in `public/` are copied to the matching path inside `dist/`.

In CS, use `stylesheet("/styles/site.css")`, `script("/scripts/site.js")` and `img("/images/photo.webp", "Description")` to reference published assets.

## Commands

- `cs new <folder>` — create a project template.
- `cs build [folder]` — compile the configured entry file and copy static assets.
- `cs dev [folder]` — build and serve the project at `127.0.0.1:<port>`; source and asset changes trigger rebuilds and browser refresh.
- `cs run <file.cs>` and `cs check <file.cs>` — run or validate a source file.
- `cs build-web <file.cs> [output.html]` — generate a standalone HTML document.

See [docs/LANGUAGE.md](docs/LANGUAGE.md), [docs/CS_WEB.md](docs/CS_WEB.md) and [docs/ROADMAP.md](docs/ROADMAP.md).

## Performance roadmap

The current runtime is intentionally small and dependency-free. Native compilation, typed intermediate representation, memory-safety rules and reproducible performance benchmarks are planned separately; CS is not yet being marketed as faster than Rust, C or Go.
