# CS

**Simple to write. Powerful by design.**

CS is an experimental, general-purpose programming language focused on concise syntax and a practical path to high-performance software.

The first targets are websites and web applications, systems, bots, and network servers. Game development and mobile tooling are planned for later.

## Current status — 0.3.1

The repository contains a Rust-based interpreter prototype and a static HTML generator with reusable web components.

Implemented:
- Variables, constants, integers, strings, booleans and null
- Arithmetic, comparisons and boolean operators
- Functions, recursion, conditions and loops
- `cs run`, `cs check` and `cs --version`
- Static HTML helpers: semantic sections, reusable CSS classes, `img`, `a`, `style` and more
- User-defined functions can build reusable components and layouts
- `cs build-web` generates a complete HTML file
- Automated tests for core behavior, HTML escaping and unsafe link schemes

**Important:** CS 0.3 is still an interpreter with a static-site generator, not yet a native optimizing compiler or a full-stack web framework. LLVM code generation, static type checking, routing, HTTP servers, async I/O, databases and bot SDKs are future work.

## Quick start

Requires Rust stable.

```sh
cd compiler
cargo test
cargo run -- run ../examples/hello.cs
cargo run -- build-web ../examples/website.cs
cargo run -- build-web ../examples/components.cs
```

## Example

```cs
title = "My first site"
content = main(
    h1("Hello!") +
    p("Built with CS.")
)
print(page(title, content))
```

Build the page:

```sh
cs build-web examples/website.cs
```

See [docs/LANGUAGE.md](docs/LANGUAGE.md), [docs/CS_WEB.md](docs/CS_WEB.md) and [docs/ROADMAP.md](docs/ROADMAP.md).
