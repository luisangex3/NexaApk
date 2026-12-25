# CS web, server and bot syntax — design preview

**Status: design proposal only.** The constructs below are examples of the intended developer experience. They are not supported by CS 0.2 yet and will not run with the current CLI.

The goal is to keep application code readable and avoid forcing users to manually wire dozens of low-level components.

## Websites

Target experience:

\`\`\`cs
web "portfolio" {
    route "/" {
        page {
            title = "My Portfolio"
            h1("Welcome!")
            text("Built with CS")
            button("Contact me") {
                link = "/contact"
            }
        }
    }
}
\`\`\`

Planned capabilities include page layouts, reusable components, styles, forms, routing, static assets and server-rendered pages.

## HTTP APIs and servers

Target experience:

\`\`\`cs
server "api" {
    port = 8080

    get "/health" {
        json({ status: "ok" })
    }

    get "/users/:id" {
        user = database.users.find(id)
        json(user)
    }
}
\`\`\`

Planned capabilities include HTTP routing, JSON, middleware, WebSockets, async I/O, database connectors, configuration and observability.

## Bots

Target experience:

\`\`\`cs
bot "helper" {
    on message {
        if message.text == "!ping" {
            reply("pong")
        }
    }
}
\`\`\`

Planned capabilities include event handlers, commands, permissions, scheduled tasks, retries and adapters for services such as Discord.

## Design constraints

- Keep the syntax short and consistent with the core language.
- Make network operations asynchronous without callback nesting.
- Provide safe defaults for secrets, permissions and input validation.
- Keep the framework optional: CS should remain useful without a web or bot framework.

These examples will become executable only after the corresponding language grammar, standard-library APIs and runtime modules are implemented and tested.
