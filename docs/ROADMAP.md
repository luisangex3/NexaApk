# CS roadmap

## 0.8.24 — Embedded SQLite foundation\n- [x] Add bundled SQLite through rusqlite so projects do not require a system SQLite install\n- [x] Expose a reusable Rust database API for workspace-confined persistent and in-memory databases\n- [x] Support parameterized execute/query/scalar operations and JSON-compatible scalar values\n- [x] Add explicit transaction begin, commit and rollback operations\n- [x] Enforce workspace path boundaries, reject symlinks/traversal and bound query results/parameters\n- [x] Add persistence, injection-resistance, transaction and path-safety tests\n- [ ] Integrate database handles and SQL calls into CS source syntax/runtime\n- [ ] Add schema migrations and a portable database interface\n\n## 0.8.23 — Reusable compiler library API
- [x] Add an explicit Rust library target named `cs_lang`
- [x] Expose compile-from-source and safe compile-from-file entry points
- [x] Expose compiled-program execution, web build and IR inspection
- [x] Attach machine-readable compiler-stage errors to library results
- [x] Route the existing CLI through the same library compiler pipeline
- [x] Add public API regression tests and preserve CLI behavior in CI
- [ ] Publish a stable capability/target manifest and structured diagnostic schema
- [ ] Add a language-server and AI adapter over the public library

## Platform architecture — design defined, implementation pending
- [x] Define the separation between CS Language, CS Engine and CS AI API
- [x] Specify local-first and self-hosted deployment modes
- [x] Specify database, file-storage, HTTP, realtime and task module boundaries
- [x] Specify REST/OpenAPI and MCP integration contracts for AI tools
- [x] Document workspace isolation, permissions, quotas and execution security
- [ ] Extract the current compiler into a reusable library without changing the CLI
- [ ] Add shared diagnostics, project and capability-report types
- [ ] Implement embedded database and local file-storage adapters
- [ ] Implement HTTP services, async tasks and remote service authentication
- [ ] Implement local MCP integration, then self-hosted REST/MCP deployment

Design documents: [Platform Architecture](PLATFORM_ARCHITECTURE.md), [CS Engine](CS_ENGINE.md), [CS AI API](CS_AI_API.md).

## 0.8.22 — Aliases for selectively imported functions
- [x] Add per-symbol `as` / `como` aliases to selective imports
- [x] Keep original exported names inside the source module
- [x] Expose only the chosen local alias in the importing namespace
- [x] Reject duplicate local names in a single selective import
- [x] Preserve private helper calls and aliases inside aliased parent modules
- [x] Add parser, loader, runtime and CI regression coverage

## 0.8.21 — Selective imports and function visibility
- [x] Add `import { name, other } from "module"` and Spanish `importar { nombre } desde "modulo"`
- [x] Import only the requested public functions into the current namespace
- [x] Keep helper calls and recursive calls inside the imported module
- [x] Add `public` / `publico` and `private` / `privado` function modifiers
- [x] Preserve public-by-default behavior for existing source files
- [x] Keep private helper functions callable internally but unavailable to module consumers
- [x] Add parser, loader, runtime and type-checking regression tests
- [x] Allow multiple selective import statements to compose the same module API
- [x] Verify unselected public functions stay unavailable to the importing file

## 0.8.20 — Directory modules and safer import paths
- [x] Resolve extensionless imports to sibling `.cs` files
- [x] Resolve directory imports through `mod.cs`
- [x] Support explicit `./` paths while rejecting `../`, absolute paths and root prefixes
- [x] Keep nested relative imports inside aliased module namespaces
- [x] Define deterministic precedence: sibling file before directory module
- [x] Add runtime, type-checker and import-resolution regression coverage
- [ ] Define package metadata and dependency resolution before external packages

## 0.8.19 — Module aliases and namespace resolution
- [x] Add `as` / `como` aliases to module imports
- [x] Resolve qualified calls such as `mate.sumar(...)` through the parser, type checker and runtime
- [x] Namespace declarations and internal calls in aliased modules
- [x] Keep nested imports inside an aliased module in the same namespace
- [x] Verify aliased calls end-to-end through the runtime
- [x] Keep unaliased imports compatible with the shared namespace
- [x] Detect duplicate functions and report both source files


## 0.8.17 — Project metadata foundations
- [x] Add project name, semantic numeric version and optional description to `cs.toml`
- [x] Validate `MAJOR.MINOR.PATCH` versions and preserve defaults for existing projects
- [x] Add metadata regression tests
- [ ] Define dependency declarations and package resolution before package installation

## 0.8.16 — Toolchain reliability
- [x] Fix the beginner lesson output check so CI creates its output folder first
- [x] Keep the CLI version, Cargo package version and documentation aligned
- [ ] Add stable module/package metadata before implementing third-party dependencies
- [ ] Define portable target interfaces for web, native desktop, Android and game runtimes


## 0.8.15 — First-run learning experience
- [x] Add `cs aprender` with a short, runnable Spanish-language lesson
- [x] Explain variables, constants, functions, output and conditions
- [x] Show the next command to run and where to find the full guide
- [x] Add a command alias test

## 0.2 — Simple language core
- [x] Lexer and parser
- [x] Variables and constants
- [x] Integers, strings, booleans and null
- [x] Functions and return values
- [x] Conditions and loops
- [x] CLI run/check and basic tests

## 0.3 — CS Web foundations
- [x] HTML helper functions and semantic elements
- [x] Safe text escaping and URL checks
- [x] Complete static HTML generation
- [x] Reusable components and CSS classes
- [x] Stylesheet, script and image references

## 0.4 — CS Web project workflow
- [x] Project scaffolding with `cs new`
- [x] Project configuration with `cs.toml`
- [x] Static public asset copying
- [x] Project builds with `cs build`
- [x] Local development server with `cs dev`
- [x] Source/asset change detection and browser refresh
- [x] Basic server path traversal protection and project tests
- [ ] Production bundling, minification and cache fingerprints
- [ ] Multi-page routing and page layouts

## 0.5 — Data collections and language core
- [x] Array and map literals, including nested values
- [x] Indexed reads and writes with bounds/type checks
- [x] Collection helpers for length, append, lookup, update, removal, membership checks and joining
- [x] For-in iteration over arrays, map keys and string characters
- [x] Deterministic map ordering and collection safety limits
- [x] Relative source imports with duplicate-load prevention, cycle detection and project-folder isolation
- [ ] Import aliases, visibility rules and package modules
- [ ] Better source diagnostics and formatter
- [ ] Comprehensive parser/runtime tests

## 0.6 — Type inference and static checks
- [x] Infer scalar, array and map expression types
- [x] Catch known invalid arithmetic, comparison, condition and index types
- [x] Validate built-in and user-function argument counts
- [x] Run type checks in `cs check`, `cs run` and web builds
- [x] Explicit variable, parameter and return type annotations
- [x] Generic array and string-keyed map annotations
- [x] Validate typed assignments, indexed updates, function arguments and returns
- [x] Type inference for unannotated custom function return values
- [ ] Better source diagnostics with line and column context

## 0.7 — Modules and project organization
- [x] Relative `.cs` imports
- [x] Recursive import loading and duplicate-load prevention
- [x] Import cycle detection and project/source folder isolation
- [x] Include imported source files in project rebuild fingerprints
- [ ] Import aliases, visibility rules and package modules
- [ ] Multi-page web routing and layouts

## 0.8 — Function inference and native compiler foundations
- [x] Iterative return-type inference across user-defined function calls
- [x] Infer recursive function returns when a concrete base case is available
- [x] Merge branch return types and account for possible fallthrough
- [x] Initial typed IR data model and AST lowering for expressions, functions, collections and control flow
- [ ] Complete semantic type propagation into IR
- [ ] Typed intermediate representation with explicit control-flow blocks
- [ ] LLVM native backend
- [ ] Release optimization levels and profiling
- [ ] Memory ownership/safety model
- [ ] Reproducible benchmarks against C, Rust and Go

## 0.8.7 — Workspace file IO and CLI arguments
- [x] Read, write and append UTF-8 text files inside a workspace
- [x] Create directories, list entries and delete regular files
- [x] Reject absolute paths, parent traversal and symbolic links
- [x] Limit text files to 5 MiB and directory listings to 10,000 entries
- [x] Expose command-line arguments through `args`, `argc` and `arg`
- [x] Static type signatures, runtime tests and runnable examples
## 0.8.8 — Collection standard library
- [x] Reverse arrays and Unicode strings
- [x] Slice arrays and strings with negative indexes and an exclusive end
- [x] Sort homogeneous arrays of numbers or strings
- [x] Sum and average numeric arrays
- [x] Remove duplicates while preserving original order, including nested values
- [x] Static type checking and IR propagation for collection helper results
- [x] Preserve user-defined function names by prioritizing user functions over built-ins
- [x] Runtime, type-checker and IR regression tests
## 0.8.6 — Numeric ranges
- [x] `range(stop)` from zero to stop (exclusive)
- [x] `range(start, stop)` for custom bounds
- [x] `range(start, stop, step)` for ascending and descending sequences
- [x] Zero-step, integer type, overflow and collection-size validation
- [x] Static type inference and IR propagation for range arrays
- [x] Runtime, type-checker and IR regression tests
## 0.8.5 — Structured loop control
- [x] `break` and `romper` exit the nearest loop
- [x] `continue` and `continuar` skip to the next iteration
- [x] Nested `if` blocks and loops propagate control flow correctly
- [x] Static validation rejects loop-control keywords outside loops
- [x] Runtime, parser, type-checker and IR regression tests
## 0.8.4 — Numeric standard library
- [x] Absolute value, min/max and range clamping
- [x] Floor, ceiling and nearest-integer rounding
- [x] Square root and exponentiation with finite-result checks
- [x] English and Spanish helper names
- [x] Runtime and static type-checking regression tests
## 0.8.3 — JSON interoperability
- [x] Parse JSON strings into CS maps, arrays and scalar values
- [x] Serialize CS values into compact JSON
- [x] Pretty-print JSON with deterministic object-key order
- [x] Reject invalid JSON and wrong argument types
- [x] Enforce collection size limits during conversion
- [x] Runtime and static type-checking regression tests
## 0.8.2 — Text standard library
- [x] Unicode-aware uppercase and lowercase conversion
- [x] Whitespace trimming
- [x] String splitting with bounded array results
- [x] String replacement with validated search values
- [x] Prefix and suffix checks
- [x] English and Spanish helper names
- [x] Runtime and static type-checking tests

## 0.8.1 — Decimal numeric support
- [x] Decimal literals with finite-value validation
- [x] Mixed integer and decimal arithmetic
- [x] Fractional division while preserving exact integer division results
- [x] Numeric comparisons across integer and decimal values
- [x] Decimal support in type checking, runtime and intermediate representation
- [x] Regression tests for decimal arithmetic, indexing and type inference
## 0.8.9 — Structured error handling
- [x] `try` / `intentar` blocks
- [x] `catch name` / `capturar name` with a local string error message
- [x] Preserve return, break and continue control flow through try blocks
- [x] Propagate errors raised inside catch blocks
- [x] Static type checking, IR lowering and nested import validation
- [x] Parser, runtime, type-checker, IR and module-loader regression tests
## 0.8.10 — Custom runtime errors
- [x] `throw value` and `lanzar value` raise catchable runtime errors
- [x] String values become their message; other values convert to text
- [x] Custom errors work with nested try/catch and propagate when uncaught
- [x] Type-checking and typed IR support
- [x] Parser, runtime and IR regression tests
## 0.8.11 — Guaranteed cleanup with finally
- [x] Optional `finally` / `finalmente` blocks after `try/catch`
- [x] Run cleanup after successful execution, caught errors, and errors raised inside catch
- [x] Preserve pending return, break, continue and errors unless finally overrides them
- [x] Type-checking, module validation and typed IR support
- [x] Parser, runtime, type-checker and IR regression tests

## 0.8.12 — Anonymous functions and callbacks
- [x] Expression lambdas with optional parameter annotations
- [x] Function values can be stored, called and passed as arguments
- [x] Named functions can be used as callbacks
- [x] `map`, `filter`, `each` and `reduce` with Spanish aliases
- [x] Closure capture, static callback checks and typed IR support
- [x] Parser, runtime, type-checker and IR regression tests

## 0.8.14 — Spanish command-line experience
- [x] Spanish aliases for executing and checking source files
- [x] Spanish aliases for creating, building and serving projects
- [x] Spanish aliases for standalone web builds and IR inspection
- [x] Keep all original English CLI commands working
- [x] Generate new website projects using the recommended CS syntax
- [x] Add command-mapping tests and real command checks in CI

## 0.8.13 — Beginner-friendly syntax
- [x] dato as the recommended alias for mutable variables
- [x] fijo as the recommended alias for constants
- [x] A consistent beginner style using funcion, mostrar, si, sino, mientras, para and retornar
- [x] A Spanish quick-start guide and runnable example
- [x] CI coverage for the recommended syntax

## 0.9 — Web servers and APIs
- [ ] HTTP client and production HTTP server
- [ ] Async I/O and structured concurrency
- [ ] Routing, middleware, JSON and WebSockets
- [ ] Database drivers and secure configuration
- [ ] Deployment and observability tools

## 1.0 — Bots and ecosystem
- [ ] Bot SDKs and event-driven APIs
- [ ] Package manager and package registry
- [ ] Language server and editor integrations
- [ ] Test runner and documentation generator

## AI-assisted project generation and tooling (planned)
- [ ] Add a structured AI project manifest and CS-specific generation instructions
- [ ] Connect model output to `cs check` and `cs build` with bounded automatic repair
- [ ] Provide a preview adapter and export editable project folders
- [ ] Expose the compiler through a stable embedding API or language-server protocol
- [ ] Keep generated code in an isolated workspace with strict path and execution limits
## Later
Game development, graphics, Android application tooling and additional targets.
