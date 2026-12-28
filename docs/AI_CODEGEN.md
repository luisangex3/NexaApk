# AI-assisted project generation with CS

**Status: design specification; the generation loop is not implemented yet.**

The goal is to let a user describe a result in natural language — for example, "create a modern portfolio with a contact form" — and receive a complete, editable CS project rather than a code snippet that must be wired together manually.

## Required generation loop

1. **Understand the request.** The model identifies the project type, screens or pages, data, interactions and assets. It asks only when a missing detail blocks a correct implementation; otherwise it uses safe, documented defaults.
2. **Create a project manifest.** The model returns a structured list of relative file paths and file contents. Source code goes in `.cs` files, public assets go under `public/`, and project settings go in `cs.toml`. It must not return shell commands as executable instructions.
3. **Write into an isolated workspace.** The host creates files only inside a generated project folder. Absolute paths, parent-directory traversal, symlinks and writes outside that folder are rejected.
4. **Validate with the real compiler.** Run `cs check` on the entry source and imported modules, then `cs build` for web projects. The model is not allowed to claim a build succeeded until the compiler reports success.
5. **Repair compiler errors.** Send the model the exact failing file, diagnostic, source excerpt and compiler version. Let it patch only affected project files, then validate again. Limit repair cycles and show the final diagnostics if the project still fails.
6. **Preview and export.** Open the built result in the host editor's preview, show the generated file tree, and let the user save or export the complete project.

## Safety and reliability

- Never execute arbitrary shell commands supplied by the model.
- Keep generated files inside a per-project sandbox and enforce file-size and file-count limits.
- Do not silently fetch or execute remote scripts. External assets and network access must be explicit.
- Treat compiler diagnostics as the source of truth. Do not invent available APIs, components or language syntax.
- Preserve the original project before applying AI edits, and make changes reviewable.
- Keep provider API keys in the existing secure credential store; never write keys into generated `.cs`, HTML, CSS or JavaScript files.

## Host integration

The current CS compiler is a standalone Rust command-line tool. Any editor, IDE, AI assistant or application can integrate it through a managed project workspace and a preview adapter. A stable compiler library and a local-first CS AI API are planned; the REST/OpenAPI and MCP boundaries are defined in [CS AI API](CS_AI_API.md) and the overall [Platform Architecture](PLATFORM_ARCHITECTURE.md). The compiler must remain usable independently of a particular host.

## Capability stages

- **Available now:** CS interpreter, type checking, modules, HTML helpers, static website projects, asset copying and local development server.
- **Next web stage:** multi-page routing, layouts, forms, JSON, HTTP endpoints, asynchronous networking and database adapters.
- **Later targets:** bot adapters, graphics/game APIs, Android application APIs, packaging and deployment.

A request outside the implemented capability set must be reported as unsupported or offered as a planned extension. The model must never fill the gap by fabricating CS functions.

## Example user experience

User: "Créame una página para mi tienda, con catálogo, precios y contacto."

The assistant should return a working CS project with `src/main.cs`, reusable components, styles and any required public assets; compile it; repair errors; and then open the preview. The user should be able to edit the `.cs` files or ask the AI to change the project.

Until the project-generation loop is implemented, this workflow is a target design, not a currently available feature.