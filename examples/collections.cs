# First-class arrays, maps and nested data in CS Web.

const products = [
    {
        "name": "CS Studio",
        "description": "Create websites with the CS programming language.",
        "price": "Free"
    },
    {
        "name": "Fast runtime",
        "description": "Keep everyday code compact and readable.",
        "price": "In development"
    },
    {
        "name": "Open projects",
        "description": "Organize source files and public assets.",
        "price": "Included"
    }
]

fn product_card(product) {
    return classed("article", "product-card",
        h2(product["name"]) +
        p(product["description"]) +
        strong(product["price"])
    )
}

cards = product_card(products[0]) +
    product_card(products[1]) +
    product_card(products[2])

styles = style("body { margin: 0; color: #252236; background: #f5f3fa; font-family: system-ui, sans-serif; }\\nmain { max-width: 960px; margin: 0 auto; padding: 36px 20px; }\\n.hero { padding: 28px; color: white; background: #30264d; border-radius: 18px; }\\n.product-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 16px; margin-top: 24px; }\\n.product-card { padding: 20px; border-radius: 14px; background: white; box-shadow: 0 8px 28px #211b3512; }\\n.product-card p { color: #666; line-height: 1.5; }\\n.product-card strong { color: #6544ad; }")

content = main(
    styles +
    header(classed("section", "hero",
        h1("Collections in CS") +
        p("This page reads product data from arrays and maps.")
    )) +
    section(
        h2("Products") +
        classed("div", "product-grid", cards)
    )
)

print(page("CS collections", content))
