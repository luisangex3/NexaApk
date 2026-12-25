//! Friendly, actionable diagnostics for people learning CS.

/// Adds a source excerpt and caret when an error contains a valid line/column
/// for the supplied file. Imported-file errors are left untouched unless the
/// diagnostic actually names this file.
pub fn with_source_context(error: &str, file_path: &str, source: &str) -> String {
    let Ok(canonical) = std::fs::canonicalize(file_path) else {
        return error.to_owned();
    };
    if !error.contains(&canonical.to_string_lossy().to_string()) {
        return error.to_owned();
    }

    let Some((line, column)) = location(error) else {
        return error.to_owned();
    };
    let Some(source_line) = source.lines().nth(line.saturating_sub(1)) else {
        return error.to_owned();
    };
    let caret_column = column.saturating_sub(1).min(source_line.chars().count());
    let gutter = line.to_string().len().max(3);

    format!(
        "{error}\n  --> {}:{line}:{column}\n{:>gutter$} |\n{line:>gutter$} | {source_line}\n{:>gutter$} | {}^",
        file_path,
        "",
        " ".repeat(caret_column),
    )
}

fn location(error: &str) -> Option<(usize, usize)> {
    let line_marker = error.find("line ")? + "line ".len();
    let line_text = &error[line_marker..];
    let line_digits = line_text.chars().take_while(char::is_ascii_digit).count();
    if line_digits == 0 { return None; }
    let line = line_text[..line_digits].parse().ok()?;

    let column_marker = line_text.find("column ")? + "column ".len();
    let column_text = &line_text[column_marker..];
    let column_digits = column_text.chars().take_while(char::is_ascii_digit).count();
    if column_digits == 0 { return None; }
    let column = column_text[..column_digits].parse().ok()?;
    if line == 0 || column == 0 { return None; }
    Some((line, column))
}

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
        Some("Open the block with { and close it with }. Example: if activo { mostrar \"Hola\" }.")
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
    use super::{render, with_source_context};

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
    fn adds_source_line_and_caret_for_errors_in_the_same_file() {
        let root = std::env::temp_dir().join(format!("cs-diagnostic-{}", std::process::id()));
        std::fs::write(&root, "var nombre = 1\\nmostrar \"hola").unwrap();
        let path = root.to_string_lossy().to_string();
        let error = format!("{path}: line 2, column 9: unterminated string");
        let source = "var nombre = 1\\nmostrar \"hola";
        let message = with_source_context(&error, &path, source);
        assert!(message.contains(&format!("--> {path}:2:9")));
        assert!(message.contains("2 | mostrar \"hola"));
        assert!(message.contains("        ^"));
        std::fs::remove_file(root).unwrap();
    }

    #[test]
    fn does_not_attach_another_modules_source_or_guess_missing_locations() {
        let root = std::env::temp_dir().join(format!("cs-diagnostic-root-{}", std::process::id()));
        let other = std::env::temp_dir().join(format!("cs-diagnostic-other-{}", std::process::id()));
        std::fs::write(&root, "root").unwrap();
        std::fs::write(&other, "other").unwrap();
        let message = with_source_context(
            &format!("{}: line 1, column 1: bad token", other.display()),
            &root.to_string_lossy(),
            "root",
        );
        assert!(!message.contains("-->"));
        let no_location = with_source_context("type mismatch", &root.to_string_lossy(), "root");
        assert_eq!(no_location, "type mismatch");
        std::fs::remove_file(root).unwrap();
        std::fs::remove_file(other).unwrap();
    }

    #[test]
    fn keeps_unknown_errors_without_inventing_a_hint() {
        assert_eq!(render("unexpected internal state"), "CS error: unexpected internal state");
    }
}
