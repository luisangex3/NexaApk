//! Friendly, actionable diagnostics for people learning CS.

/// Formats a compiler/runtime error and adds a short correction hint when the
/// error matches a common beginner mistake.
pub fn render(error: &str) -> String {
    let lower = error.to_ascii_lowercase();
    let hint = if lower.contains("undefined variable") {
        Some("Define the variable before using it, for example: var nombre = \"Ada\".")
    } else if lower.contains("undefined function") {
        Some("Check the function name, or define it first with: funcion nombre() { ... }.")
    } else if lower.contains("unknown type") {
        Some("Use a supported type: number, string, boolean, null, any, array<T> or map<string, T>.")
    } else if lower.contains("unterminated string") {
        Some("Close the text with a matching double quote. Example: mostrar \"Hola\".")
    } else if lower.contains("unexpected character") {
        Some("Check for a typo or unsupported symbol. CS supports operators such as +, -, *, /, == and &&.")
    } else if lower.contains("expected a new line") {
        Some("Put each instruction on its own line, or separate instructions with a semicolon.")
    } else if lower.contains("expected '{'") || lower.contains("expected '}'") {
        Some("Open the block with { and close it with }. Example: si activo { mostrar \"Hola\" }.")
    } else if lower.contains("expected '('") || lower.contains("expected ')'") {
        Some("Check the parentheses around function parameters or arguments.")
    } else if lower.contains("expects") && lower.contains("argument") {
        Some("Compare the number of values passed in the call with the function definition.")
    } else if lower.contains("cannot combine") || lower.contains("incompatible types") || lower.contains("type error") {
        Some("Use compatible values in this operation. Convert or correct the value so both sides have the expected type.")
    } else if lower.contains("condition") && lower.contains("boolean") {
        Some("Conditions must be true or false. Compare values, for example: si edad >= 18 { ... }.")
    } else if lower.contains("array index") || lower.contains("map key") || lower.contains("index") && lower.contains("number") {
        Some("Arrays use numeric indexes such as items[0]; maps use text keys such as user[\"name\"].")
    } else if lower.contains("division by zero") {
        Some("The divisor cannot be zero. Check the value before dividing.")
    } else if lower.contains("overflow") {
        Some("The result is outside the supported 64-bit integer range. Use smaller values or split the calculation.")
    } else if lower.contains("cannot read") || lower.contains("no such file") || lower.contains("not found") {
        Some("Check that the file exists and that its path is relative to the current source file.")
    } else {
        None
    };

    match hint {
        Some(hint) => format!("CS error: {error}\\n  Help: {hint}"),
        None => format!("CS error: {error}"),
    }
}

#[cfg(test)]
mod tests {
    use super::render;

    #[test]
    fn explains_common_undefined_name_errors() {
        let message = render("undefined variable 'nombre'");
        assert!(message.contains("CS error: undefined variable 'nombre'"));
        assert!(message.contains("Help:"));
        assert!(message.contains("Define the variable"));
    }

    #[test]
    fn explains_syntax_and_type_errors() {
        assert!(render("line 2, column 4: unterminated string").contains("Close the text"));
        assert!(render("type error for '+': cannot combine number and string").contains("compatible values"));
    }

    #[test]
    fn keeps_unknown_errors_without_inventing_a_hint() {
        assert_eq!(render("unexpected internal state"), "CS error: unexpected internal state");
    }
}
