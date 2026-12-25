# CS

**Simple to write. Powerful by design.**

CS is an experimental, general-purpose programming language focused on a concise syntax and a practical path to high-performance software.

The first targets are websites and web applications, systems, bots, and network servers. Game development and mobile tooling are planned for later.

## Current status — 0.2

The repository contains a Rust-based interpreter prototype with:
- Variables and constants
- Integers, strings, booleans and null
- Arithmetic, comparison and boolean operators
- Functions, parameters and return values
- if/else, while and range-based for loops
- \`cs run\`, \`cs check\` and \`cs --version\`
- Basic automated tests

**Important:** CS 0.2 is an interpreter, not yet a native optimizing compiler. LLVM code generation, static type checking, memory-safety guarantees, web/server libraries and bot SDKs are planned and are not claimed to work yet.

## Quick start

Requires Rust stable.

\`\`\`sh
cd compiler
cargo run -- run ../examples/hello.cs
cargo run -- run ../examples/functions.cs
cargo test
\`\`\`

## Example

\`\`\`cs
fn greet(name) {
    return "Hello, " + name
}

user = "world"
print(greet(user))

for i in 3 {
    print(i)
}
\`\`\`

## Repository layout

- \`compiler/\` — Rust implementation of the CS language frontend and interpreter.
- \`examples/\` — runnable programs written in CS.
- \`docs/\` — language specification and roadmap.

## Design principles

1. Concise syntax for everyday work.
2. Performance driven by measurement and optimization.
3. Safe defaults and clear diagnostics.
4. A useful standard library for web, networking, files and concurrency.
5. No fake performance claims: benchmark every optimization.

See [docs/LANGUAGE.md](docs/LANGUAGE.md) and [docs/ROADMAP.md](docs/ROADMAP.md).
