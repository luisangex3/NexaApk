# CS Platform Architecture

**Status: architectural specification — proposed, not implemented.**  
**Applies to:** CS Language, CS Engine and CS AI API.

This document defines how CS can grow from its current Rust interpreter prototype into a local-first development platform. It is a design contract for future work, not a claim that the planned features already exist.

## 1. Product vision

CS should let developers build websites, backend services, Android and desktop applications, games, automation tools and AI integrations with one language and a coherent set of libraries.

The platform has three products that share one foundation:

1. **CS Language** — syntax, compiler pipeline, type system, intermediate representation, runtime, standard library and package tooling.
2. **CS Engine** — reusable services for databases, files, networking, servers, security and application/game hosts.
3. **CS AI API** — stable, permissioned interfaces that let an IDE, an AI assistant or another application inspect, validate, build and safely operate on CS projects.

The platform must work without a CS cloud account. Local execution and self-hosting are first-class; a hosted service may be offered later, but is optional and cannot be a prerequisite for using the language.

## 2. Architectural rules

- **Local first:** a developer can use the compiler, embedded database and local file storage offline.
- **Self-hostable:** services that need a shared network endpoint can run on a server controlled by the developer.
- **One implementation per capability:** CLI, REST API and MCP adapters call the same application services; they must not implement different compilers or build rules.
- **Small core, optional modules:** a simple program should not pay the memory or binary-size cost of every engine feature.
- **Stable boundaries:** language syntax, compiler API, engine interfaces and network contracts are versioned separately.
- **Safe by default:** untrusted projects run in a restricted workspace with bounded CPU, memory, time, output and network access.
- **Honest capability reporting:** tools return the compiler version, supported features and real diagnostics. No adapter may invent a successful build.
- **Portable foundations:** platform-specific features sit behind interfaces so desktop, Android, server and game targets can supply different implementations.

## 3. High-level architecture

```text
                     Developer / IDE / AI assistant
                                  |
                    +-------------+-------------+
                    |                           |
                CS CLI / SDK                 CS AI API
                    |                    REST + OpenAPI / MCP
                    +-------------+-------------+
                                  |
                         CS application services
                                  |
          +-----------------------+-----------------------+
          |                       |                       |
      CS Language              CS Engine              Project host
          |                       |                       |
   Lexer / Parser          Database adapters        Workspace manager
   AST / HIR                File storage             Build jobs
   Type checker             HTTP / WebSocket          Artifact export
   IR                       Auth / Config             Preview adapter
   Runtime                  Scheduler / Tasks
   Standard library         App / Game hosts
          |                       |
          +----------- Runtime contracts ------------+
                                  |
                 Local machine or developer-owned server
```

The CS Language remains usable by itself. CS Engine is an optional runtime capability set. CS AI API is an adapter around project/compiler services, not a second language implementation.

## 4. CS Language layer

The existing Rust compiler should evolve toward a reusable library while preserving the `cs` command-line program.

Proposed pipeline:

1. Source loading and diagnostics.
2. Lexer and parser.
3. AST and a normalized high-level representation (HIR).
4. Name resolution and module graph.
5. Type checking and semantic validation.
6. Typed IR lowering.
7. Runtime execution or a future backend.
8. Standard-library and engine capability linking.

The current repository has a lexer, parser, module loader, type checker, initial IR, runtime and CLI in `compiler/src`. It does not yet have a stable public library interface or complete typed SSA IR. Refactoring should happen incrementally; do not split every file into a separate crate before the interfaces settle.

### Future public compiler API

The Rust library now exposes a first, versioned surface through `compiler/src/lib.rs`: `compile_source`, `compile_file`, `compile_file_with_root`, `run_source`, `run_file`, and the `CompiledProgram` methods `ir`, `run`, `run_in_workspace` and `build_web`. The CLI now calls this same pipeline. See [Rust Library API](RUST_API.md). The fuller capability and diagnostics contracts remain future work.\n\nThe long-term Rust API should grow toward:

- `parse(source, options) -> diagnostics + syntax tree`
- `check(project, options) -> diagnostics + typed project metadata`
- `build(project, target, options) -> build result + artifacts`
- `run(project, options) -> execution result` only when the selected runtime and sandbox permit execution
- `capabilities() -> supported features, targets and API versions`

These are conceptual Rust interfaces, not existing exported functions. The CLI, editor integrations and AI service should call this same library.

## 5. CS Engine

CS Engine is a modular collection of runtime services. Its detailed module contracts are in [CS Engine](CS_ENGINE.md).

| Module | Responsibility | First implementation |
|---|---|---|
| `engine::database` | Persistent structured data, queries, transactions and migrations | Embedded SQLite adapter |
| `engine::storage` | Files, streams, metadata, quotas and backends | Local filesystem backend |
| `engine::net` | HTTP client and shared networking primitives | Bounded HTTP client |
| `engine::server` | HTTP routes, middleware and JSON responses | Local development/server API foundation |
| `engine::realtime` | WebSocket sessions and events | After async runtime foundations |
| `engine::auth` | Password hashing integration, tokens, sessions and access policies | Server-side only; explicit configuration |
| `engine::config` | Environment and secret loading | Never embed secrets in client APKs |
| `engine::tasks` | Async tasks, cancellation, timeouts and scheduling | After concurrency model is designed |
| `engine::app` | Platform-neutral application services | Later |
| `engine::game` | Input, assets, audio, scenes and rendering adapters | Later; graphics backends remain optional |

Engine modules must have capability boundaries. For example, a game that only uses local storage must not automatically link the HTTP server or authentication service.

## 6. Data and file architecture

CS must distinguish two different problems:

- A **database** stores structured records and relations.
- A **file store** stores large binary objects such as images, videos, documents and game assets.

The database may store file metadata (key, owner, size, MIME type, checksum and timestamps), but large file contents should normally live in the storage backend.

### Database strategy

Start with an embedded SQLite adapter for local apps and tools. SQLite is an in-process, serverless, zero-configuration SQL engine that stores a database in an ordinary file. It supports transactions and does not require a separate database server. This is a strong local-first default, not a claim that every workload should use SQLite. See [SQLite's architecture overview](https://www.sqlite.org/about.html) and [zero-configuration explanation](https://www.sqlite.org/zeroconf.html).

Keep a driver interface so a future CS service can optionally connect to a remote SQL server. The same high-level query and migration APIs should be retained where semantics match.

### File storage strategy

Start with a local filesystem backend. Add a self-hosted remote object-storage backend later. Both implement the same storage contract and enforce:

- workspace or tenant isolation;
- normalized object keys and path traversal rejection;
- maximum object size and per-owner quotas;
- streaming upload/download (do not read an entire large file into memory);
- content length, MIME type and checksum validation;
- explicit overwrite and delete semantics;
- authorization on every read/write;
- resumable multipart transfers only when the backend supports them.

Local storage works offline. Shared remote storage requires a running server, a network and physical disk capacity supplied by the operator. CS will not promise unlimited free cloud storage.

## 7. Runtime and deployment modes

| Mode | Where it runs | Data location | Network requirement |
|---|---|---|---|
| Embedded | Inside an app or CLI process | Device/local files | None for local features |
| Local host | Developer's computer | Local workspace | Loopback only by default |
| Self-hosted server | Developer-controlled machine | Operator's disks | LAN/Internet as configured |
| Hosted service | Optional future CS-operated infrastructure | Hosted storage | Internet; subject to quotas and cost |

The same Engine interfaces should be used in each mode, with different adapters. Embedded mode must never silently start a public listener. A server intended for external access must require explicit bind configuration, authentication and TLS termination.

## 8. CS AI API

The REST/MCP contract is specified in [CS AI API](CS_AI_API.md). Its responsibilities are deliberately narrow:

- expose compiler capabilities and version information;
- create and inspect isolated project workspaces;
- read and write files inside an authorized workspace;
- validate, build and inspect diagnostics;
- track and cancel bounded jobs;
- return build artifacts or preview metadata;
- provide equivalent MCP tools for compatible AI hosts.

The API does not expose arbitrary shell execution. It must not receive or expose API keys embedded in source files. The local MCP adapter and remote REST service call the same project services.

## 9. Security model

Security must be designed before remote code execution is enabled.

### Workspace boundaries
- Each project/job receives a dedicated workspace.
- Resolve and validate every path under the workspace root.
- Reject absolute paths, parent traversal, symlinks and special files unless a reviewed feature explicitly supports them.
- Enforce file count, file size, total workspace size and artifact size limits.

### Execution boundaries
- Validation and type checking are separate from execution.
- Build/run jobs receive CPU, memory, wall-clock, output and temporary-disk limits.
- Network access is denied by default and enabled only by an explicit policy.
- Shell/process execution is unavailable to generated code by default.
- Remote execution should run in a restricted worker process/container with OS-level controls; a language-level check alone is not a security boundary.
- Destructive operations and external publication require user approval.

### Identity and secrets
- Local CLI use should not require a cloud account.
- Remote API access requires authenticated identities or scoped tokens.
- Tokens must be audience-bound, short-lived where practical, stored securely and never logged.
- Permissions are scoped to workspace and action: read, write, validate, build, run, publish.
- Client-side APKs must not contain server secrets; privileged credentials belong on the server.

## 10. Versioning and compatibility

- Language/compiler version: semantic versioning.
- Engine module APIs: stable interfaces with explicit capability/version negotiation.
- REST API: `/v1` prefix and additive changes within a version.
- MCP adapter: follow the official protocol version supported by the implementation; do not invent a private MCP dialect.
- Build artifacts include source revision, compiler version, target and build configuration.
- Errors use stable machine-readable codes plus human-readable messages.

## 11. Implementation sequence

### Foundation — now
- [x] Write this platform architecture and the Engine/API specifications.
- [x] Extract a reusable compiler library without changing CLI behavior.
- [ ] Define shared diagnostics, project and capability data types.
- [ ] Keep the current interpreter behavior covered by regression tests.

### Engine foundations
1. Add embedded database support with migrations, parameters and transactions.
2. Add a safe local file-storage interface with streaming.
3. Add HTTP client, then HTTP server and JSON routing.
4. Define async tasks, cancellation and structured concurrency before WebSockets.
5. Add server authentication, quotas and audit logging before remote multi-user storage.
6. Add WebSockets and shared remote file storage.

### AI integration
1. Publish compiler capabilities and a versioned project API.
2. Implement local MCP over a local process transport.
3. Publish OpenAPI for the remote REST API.
4. Add authenticated self-hosted REST/MCP deployment.
5. Consider a hosted service only after isolation, monitoring, quotas, abuse controls and operating costs are understood.

### Later targets
- Android/desktop application SDKs.
- Game runtime and rendering/audio/input backends.
- Package manager and trusted package distribution.
- Optional cloud hosting and deployment adapters.

## 12. Decisions deliberately postponed

- A custom database storage engine: use an embedded, tested engine first; revisit only if benchmarks or portability requirements justify it.
- A custom object-storage network protocol: begin with local storage and a documented backend interface.
- A JIT/native backend: stabilize type semantics and typed IR first.
- A universal GUI/game engine: keep the language core independent and use optional target adapters.
- A hosted free tier: infrastructure, bandwidth, abuse prevention and storage have real operating costs.

## 13. Reference standards

- [SQLite — About and architecture](https://www.sqlite.org/about.html)
- [SQLite — Zero configuration](https://www.sqlite.org/zeroconf.html)
- [OpenAPI Specification](https://spec.openapis.org/oas/latest.html)
- [Model Context Protocol — Specification](https://modelcontextprotocol.io/specification/2025-06-18)
- [Model Context Protocol — Authorization](https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization)
- [Model Context Protocol — Tools](https://modelcontextprotocol.org/specification/2026-07-28/server/tools)
