# CS Engine

**Status: architecture specification with an initial SQLite Rust adapter implemented in CS 0.8.24; the broader Engine remains in development.**  
See [Platform Architecture](PLATFORM_ARCHITECTURE.md) for the overall system.

CS Engine is the runtime-services layer that lets CS programs use databases, files, networking and application capabilities without depending on a vendor-operated cloud service. A local program can use local adapters; a server can expose selected services to other devices.

## 1. Module boundaries

The proposed logical modules are:

| Module | Public responsibility | Must not own |
|---|---|---|
| `database` | Structured records, SQL queries, transactions, migrations and backup | Large binary file delivery |
| `storage` | Binary objects, streams, metadata and quotas | Relational query engine |
| `net::http` | Outbound HTTP requests | Server route registration |
| `server::http` | Inbound requests, routes and middleware | Compiler internals |
| `realtime` | WebSocket sessions and event delivery | Persistent source of truth |
| `auth` | Identity, sessions, tokens and authorization policies | Client-side secret storage |
| `config` | Configuration and secret providers | Logging secret values |
| `tasks` | Async tasks, cancellation, deadlines and scheduling | Unbounded detached work |
| `app` | Platform-neutral app services | Android-specific UI |
| `game` | Input, assets, audio, scenes and renderer interfaces | Mandatory heavyweight graphics dependencies |

Initially, keep implementation modules inside the current Rust compiler crate. Extract separate crates only when dependencies and public boundaries are stable.

## 2. Database subsystem

### First adapter

Use SQLite as the first embedded driver for local and single-node workloads. It is an in-process library, uses an ordinary database file and does not require a separate database server. This allows offline use and zero cloud-service dependency. SQLite is not a universal replacement for a remote multi-writer database server; the adapter boundary must leave room for other drivers.

### Contract

Conceptual API (syntax is illustrative and not supported by today's compiler):

```cs
dato db = database.open("data/app.db")

db.execute(
    "CREATE TABLE IF NOT EXISTS players (id INTEGER PRIMARY KEY, name TEXT, level INTEGER)"
)

db.execute(
    "INSERT INTO players (name, level) VALUES (?, ?)",
    ["Kirito", 25]
)

dato players = db.query(
    "SELECT id, name, level FROM players WHERE level >= ?",
    [10]
)

db.transaction(funcion(tx) {
    tx.execute("UPDATE players SET level = ? WHERE id = ?", [26, 1])
})
```

### Required semantics

- Parameterized statements; never concatenate user input into SQL.
- Prepared-statement reuse where it is safe and useful.
- Explicit transaction boundaries with rollback on failure.
- Typed row/value conversion and structured database errors.
- Schema migrations with ordered version numbers and rollback policy.
- Backup and restore APIs that use the database engine's safe backup mechanism.
- Connection and statement lifecycle management.
- Busy timeout, transaction isolation and journal mode documented per driver.
- Database file paths restricted to the project/app data directory unless a host explicitly grants broader access.
- No hidden network access from the embedded driver.

The first public API should be small: `open`, `execute`, `query`, `transaction`, `migrate`, `backup` and `close`. Do not expose raw driver handles in user-facing CS code.

## 3. Storage subsystem

### Backends

1. **Local filesystem:** first implementation; stores objects under an app/project data root.
2. **Self-hosted object store:** later implementation; stores content on an operator's server and exposes authenticated HTTP operations.
3. **Optional compatible providers:** only later, through adapters, without making a vendor account mandatory.

### Contract

```cs
storage.put("avatars/user-42.webp", file_stream, {
    content_type: "image/webp",
    overwrite: false
})

dato info = storage.stat("avatars/user-42.webp")
dato stream = storage.open_read("avatars/user-42.webp")
storage.delete("avatars/old.webp")
```

The stream values above are conceptual. The language needs streaming/async primitives before this exact surface can be implemented.

### Object rules

An object has a key, size, MIME type, checksum, creation time and optional owner metadata. Metadata may be stored in the database; the object bytes live in the storage backend.

Required features:
- stream uploads and downloads with bounded buffers;
- atomic replace or explicitly non-atomic semantics;
- safe object-key normalization;
- per-project/tenant access controls;
- configurable file count, object size and total storage quotas;
- checksums and content-length verification;
- pagination for list operations;
- explicit delete/retention policy;
- optional resumable multipart uploads for remote backends;
- temporary upload tokens or signed URLs only after a real authorization layer exists.

Do not store large image/video contents as database rows by default. Do not promise free remote storage without an operator supplying disks and bandwidth.

## 4. Networking and server

### HTTP client
Provide typed request/response objects, timeouts, redirect policy, TLS verification, bounded response bodies and explicit network permissions. Do not silently let every script access arbitrary hosts.

### HTTP server
Provide route registration, path parameters, query parsing, JSON encoding/decoding, middleware, graceful shutdown, request limits, timeouts and structured errors. Bind to loopback by default for local development. External listening must be explicit.

### WebSockets
Add only after async I/O, cancellation, backpressure and task ownership are established. WebSockets deliver events; durable state still belongs in the database or storage layer.

## 5. Identity, configuration and secrets

- Support secure password hashing through a vetted implementation; never invent a password hash.
- Provide opaque sessions and scoped access tokens.
- Authorization checks apply at every route and object operation.
- Store service secrets in host environment/secret providers, never in APK resources or source-control files.
- Provide safe configuration loading and redact secrets from logs and diagnostics.

Authentication is a server capability. A local-only app should not need user accounts merely to open its embedded database.

## 6. Resource model

Each server request/task receives:
- a deadline and cancellation token;
- a maximum memory/buffer budget;
- a maximum request/body size;
- a maximum number of open files/connections;
- bounded log/output capture;
- an explicit network and storage permission set.

All long-lived tasks must have an owner and a shutdown path. Avoid detached tasks that can accumulate forever.

## 7. Proposed Rust interfaces

These are architectural contracts, not code that exists in the repository:

```rust
trait DatabaseDriver {
    fn open(&self, options: DatabaseOptions) -> Result<Database, EngineError>;
}

trait Database {
    fn execute(&mut self, sql: &str, parameters: &[DbValue]) -> Result<ChangeSet, EngineError>;
    fn query(&mut self, sql: &str, parameters: &[DbValue]) -> Result<RowSet, EngineError>;
    fn transaction(&mut self, operation: &mut dyn FnMut(&mut dyn Database) -> Result<(), EngineError>) -> Result<(), EngineError>;
    fn close(self) -> Result<(), EngineError>;
}

trait StorageBackend {
    fn put(&self, key: ObjectKey, source: &mut dyn Read, options: PutOptions) -> Result<ObjectMetadata, EngineError>;
    fn open_read(&self, key: &ObjectKey) -> Result<Box<dyn Read>, EngineError>;
    fn stat(&self, key: &ObjectKey) -> Result<ObjectMetadata, EngineError>;
    fn delete(&self, key: &ObjectKey) -> Result<(), EngineError>;
}
```

The final interfaces may use async traits and stream types once the CS concurrency design is decided. Do not freeze blocking signatures into the public API prematurely.

## 8. Implementation order

1. Agree on typed values and error model shared with the compiler.
2. [x] Add embedded SQLite adapter foundation and workspace-safe parameterized API.
3. Integrate database handles into CS syntax/runtime and add migration tests.
4. Add local storage backend with traversal, symlink, quota and streaming tests.
5. Add HTTP client with explicit policy and bounded responses.
6. Build the async/task model.
7. Add HTTP server and authentication.
8. Add remote storage and WebSockets.
8. Add app/game adapters separately from the small language runtime.
