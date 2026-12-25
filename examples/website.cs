# Build a small static website with CS Web.
title = "Welcome to CS"
styles = style("body { font-family: system-ui, sans-serif; max-width: 720px; margin: 48px auto; padding: 0 20px; color: #222; } h1 { color: #7656d6; }")

content = main(
    styles +
    h1("Hello from CS!") +
    p("A website generated with a few lines of CS.") +
    p("Simple syntax. Fast tools. Your ideas.") +
    a("Explore the CS project", "https://github.com/luisangex3/NexaApk")
)

print(page(title, content))
