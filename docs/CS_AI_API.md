# CS AI API

**Status: design specification — no API server or MCP server is implemented yet.**  
See [Platform Architecture](PLATFORM_ARCHITECTURE.md) for the component overview.

The CS AI API lets an AI assistant, IDE or another application use the real CS compiler and project tooling. It must be a safe control plane for projects and build jobs, not an unrestricted remote shell.

## 1. Two compatible entry points

### REST API

A versioned HTTP API for remote integrations:

- base path: `/v1`;
- JSON request/response bodies;
- OpenAPI document published with each API release;
- authenticated, scoped access for remote use;
- asynchronous job IDs for builds and any permitted execution.

### MCP adapter

An MCP server exposes the same application services as discoverable tools to compatible AI hosts. MCP is an adapter, not a separate compiler or project manager.

- **Local mode:** use a local process transport so the host can run CS on the user's machine without publishing a network port.
- **Remote/self-hosted mode:** use the official HTTP transport and authorization model supported by the implementation.
- Tool calls must remain reviewable and cancellable. Mutating or destructive tools should support host/user approval.

Follow the official [MCP specification](https://modelcontextprotocol.io/specification/2025-06-18), its [authorization requirements](https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization) for HTTP deployments and its [tool model](https://modelcontextprotocol.org/specification/2026-07-28/server/tools). Publish the REST contract using the [OpenAPI Specification](https://spec.openapis.org/oas/latest.html).

## 2. Initial REST resource model

| Method | Path | Purpose |
|---|---|---|
| GET | `/v1/health` | Service readiness; no secrets or internal paths |
| GET | `/v1/capabilities` | Compiler version, targets, language features and limits |
| POST | `/v1/workspaces` | Create an isolated project workspace |
| GET | `/v1/workspaces/{id}` | Read workspace metadata |
| GET | `/v1/workspaces/{id}/files` | List files inside the workspace |
| GET | `/v1/workspaces/{id}/files/{path}` | Read one project file |
| PUT | `/v1/workspaces/{id}/files/{path}` | Write/replace one file |
| POST | `/v1/workspaces/{id}/validate` | Parse, resolve modules and type-check |
| POST | `/v1/workspaces/{id}/builds` | Start a bounded build job |
| GET | `/v1/jobs/{job_id}` | Inspect job state and diagnostics |
| POST | `/v1/jobs/{job_id}/cancel` | Request cancellation |
| GET | `/v1/artifacts/{artifact_id}` | Download a validated build artifact |

Workspace IDs and artifact IDs are opaque, unguessable values. A request must be authorized against the owner and workspace scope. Paths are relative to the workspace and are never interpreted as arbitrary host paths.

Do **not** expose a general `POST /shell` or unrestricted command runner. A future run endpoint, if justified, must be separately permissioned, disabled by default on remote deployments and subject to strict worker isolation.

## 3. Request and response shapes

Create a workspace:

```http
POST /v1/workspaces
Authorization: Bearer <scoped-token>
Content-Type: application/json
```

```json
{
  "name": "sample-game-tools",
  "template": "console",
  "compiler_channel": "stable"
}
```

Response:

```json
{
  "workspace_id": "ws_opaque_id",
  "state": "ready",
  "compiler_version": "0.8.x"
}
```

Validate project:

```http
POST /v1/workspaces/ws_opaque_id/validate
Content-Type: application/json
```

```json
{
  "entry": "src/main.cs",
  "target": "interpreter"
}
```

Response:

```json
{
  "valid": false,
  "diagnostics": [
    {
      "code": "CS_NAME_NOT_FOUND",
      "severity": "error",
      "message": "Unknown function 'render_scene'.",
      "file": "src/main.cs",
      "line": 12,
      "column": 5
    }
  ]
}
```

Build jobs return a job resource instead of holding the HTTP request open:

```json
{
  "job_id": "job_opaque_id",
  "state": "queued",
  "status_url": "/v1/jobs/job_opaque_id"
}
```

Job states are `queued`, `running`, `succeeded`, `failed` and `cancelled`. Terminal results include compiler version, target, diagnostics, elapsed time and artifact references where applicable.

All write/build requests should accept an `Idempotency-Key` so a client retry does not accidentally duplicate a workspace mutation or build.

## 4. MCP tool catalogue

Initial tools should be narrowly scoped:

| Tool | Behavior |
|---|---|
| `cs.capabilities` | Return supported syntax, targets, limits and compiler version |
| `cs.workspace.create` | Create a project workspace from an approved template |
| `cs.workspace.list_files` | List project-relative paths |
| `cs.workspace.read_file` | Read a file inside that workspace |
| `cs.workspace.write_file` | Write a file inside that workspace |
| `cs.project.validate` | Run compiler validation and return diagnostics |
| `cs.project.build` | Start a bounded build job |
| `cs.job.status` | Read a job result |
| `cs.job.cancel` | Cancel a running job |
| `cs.artifact.export` | Export a generated artifact after authorization |

A future preview tool can return a short-lived local/host URL. A future run tool must require an explicit execution permission and confirmation policy.

## 5. AI-assisted development loop

1. Discover compiler version and capabilities.
2. Create a workspace with an approved template.
3. Write project files only through workspace operations.
4. Validate the entry point and imported modules.
5. Read structured diagnostics and repair only the affected files.
6. Build the project and poll the job status.
7. Preview/export the artifact after success.
8. Ask the user before deployment, publication, deleting data or connecting external services.

The AI must not claim that a feature exists unless `/capabilities` reports it. Build success comes only from a successful compiler/build job.

## 6. Authentication and authorization

- Local process mode should use the OS user boundary and an explicitly selected workspace root.
- Remote REST/MCP requires HTTPS and authenticated identities or scoped tokens.
- Use short-lived, audience-bound credentials where the identity provider supports them.
- Scope tokens to workspace and operations: `workspace:read`, `workspace:write`, `project:validate`, `project:build`, and separately `project:run`.
- Do not send server secrets to the model or write them into generated files.
- Redact tokens, environment secrets and private file paths from logs.
- Apply rate limits, concurrency limits and workspace quotas per identity.

## 7. Worker isolation

Validation, build and execution are different operations. Build workers must still treat project content as untrusted.

Each worker must have:
- a dedicated temporary workspace;
- strict path and symlink checks;
- CPU, memory, wall-clock, output and disk limits;
- outbound network disabled unless explicitly permitted;
- no unrestricted shell or host process access;
- limited artifact access;
- cancellation and automatic cleanup;
- audit records for mutating operations.

A language-level sandbox is not enough for remote multi-tenant execution. Use operating-system isolation and a restricted worker boundary. A public hosted service is not part of the initial implementation.

## 8. Compatibility and errors

- REST routes are versioned under `/v1`.
- Publish an OpenAPI description and generated examples for every release.
- Return stable error codes such as `CS_AUTH_REQUIRED`, `CS_PERMISSION_DENIED`, `CS_WORKSPACE_NOT_FOUND`, `CS_PATH_INVALID`, `CS_VALIDATION_FAILED`, `CS_BUILD_FAILED` and `CS_QUOTA_EXCEEDED`.
- Keep human-readable messages separate from machine-readable codes.
- Advertise optional features through capability negotiation rather than assuming every server supports them.

## 9. Initial release boundaries

The first usable integration should be local:

1. extend and stabilize the new reusable Rust compiler library;
2. expose a small local project API;
3. implement local MCP tools for capability discovery, file operations, validation and builds;
4. keep all projects in a user-approved workspace;
5. do not include remote execution, public hosting, cloud database or cloud storage in this milestone.

Remote REST deployment comes after authentication, isolation, quotas and audit logging are implemented and tested.
