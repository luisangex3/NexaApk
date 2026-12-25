# Reusable components and semantic layouts in CS Web.

fn feature_card(title, description, image_path) {
    return classed("article", "feature-card",
        img(image_path, title) +
        h2(title) +
        p(description)
    )
}

styles = style("body { font-family: system-ui, sans-serif; margin: 0; color: #20202a; background: #f6f5fa; }\\nmain { max-width: 900px; margin: 0 auto; padding: 40px 20px; }\\n.hero { padding: 28px; border-radius: 18px; background: #211b35; color: white; }\\n.cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 18px; }\\n.feature-card { overflow: hidden; padding: 18px; border-radius: 14px; background: white; box-shadow: 0 8px 28px #211b3512; }\\n.feature-card img { width: 100%; height: 140px; object-fit: cover; border-radius: 10px; }")

content = main(
    styles +
    header(classed("section", "hero",
        h1("CS Web Components") +
        p("Build reusable cards and layouts with simple functions.")
    )) +
    section(
        h2("Featured") +
        classed("div", "cards",
            feature_card("Reusable cards", "Create a component once and use it across pages.", "assets/cards.webp") +
            feature_card("Semantic HTML", "Use meaningful page sections and accessible images.", "assets/layout.webp")
        )
    ) +
    footer(p("Made with CS"))
)

print(page("CS Web Components", content))
