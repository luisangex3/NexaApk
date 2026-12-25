# CS

**Simple to write. Powerful by design.**

CS is an experimental, general-purpose programming language focused on a concise syntax and a practical path to high-performance native software.

The first development targets are:
- Web applications and websites
- Systems and command-line tools
- Bots and automation
- Network services and backend servers

Games and mobile application tooling are planned for later phases.

## Status

CS is in its early **0.1 foundation** stage. The current implementation is a Rust-based language toolchain prototype with a lexer, parser, evaluator and command-line interface. It is not yet a native optimizing compiler. Native code generation, static type checking, memory-safety guarantees and production web/server libraries are future milestones.

## Quick start

Requires Rust (stable).

```sh
cd compiler
cargo run -- run ../examples/hello.cs
```

Check syntax without executing:

```sh
cargo run -- check ../examples/hello.cs
```

## First CS program

```cs
message = "Hello from CS!"
print(message)

total = 20 + 22
print(total)
```

## Repository layout

- `compiler/` — Rust implementation of the CS command-line tool and language frontend.
- `docs/` — language design and roadmap.
- `examples/` — small programs written in CS.

## Design principles

1. **Readable syntax:** common tasks should require little ceremony.
2. **Performance as an engineering goal:** optimize using benchmarks, not claims.
3. **Predictability:** explicit errors and deterministic behavior.
4. **Useful standard library:** web, networking, files, processes and concurrency.
5. **Incremental maturity:** interpreter first, then typed IR and native code generation.

## Roadmap

- [x] Initial lexer and parser
- [x] Basic values, variables and print
- [x] Command-line `run` and `check`
- [ ] Functions, conditionals, loops and modules
- [ ] Static type system
- [ ] LLVM native backend and release builds
- [ ] Package manager and standard library
- [ ] HTTP server and web framework
- [ ] Bot integrations and async networking
- [ ] Production-grade documentation and editor support

## License

MIT. See [LICENSE](LICENSE).
