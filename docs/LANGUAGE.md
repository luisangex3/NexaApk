# CS language — 0.8.22

CS source files use the `.cs` extension. The language aims to keep everyday code concise while allowing a future statically typed, optimizing compiler.

## Comments and statements

Use `# comment` or `// comment`. Newlines or semicolons separate statements. Braces group blocks.

## Friendly syntax (beginner mode)

CS keeps older English and Spanish aliases for compatibility. For new programs, use one consistent beginner-friendly style: dato, fijo, funcion, mostrar, si, sino, mientras, para, en and retornar.

```cs
dato nombre = "Ada"

funcion saludar(persona: string) {
    mostrar "Hola, " + persona
}

saludar(nombre)
```

These words are interchangeable:

| Traditional form | Friendly alternatives |
|---|---|
| `let` | `var`, `dato` |
| `fn` | `function`, `func`, `funcion` |
| `print(value)` | `mostrar value`, `imprimir value`, `say value`, `show value` |
| `if` / `else` | `si` / `sino` |
| `while` | `mientras` |
| `for` / `in` | `para` / `en` |
| `return` | `retornar` |
| `true` / `false` / `null` | `verdadero` / `falso` / `nulo` |
| `const` / `import` | `constante`, `fijo` / `importar` |
| `&&` / `||` / `!` | `y` / `o` / `no` |

You may omit the parentheses when displaying a value: `mostrar nombre`. The original `print(nombre)` form remains valid, so old examples and projects keep working. The Spanish keywords are written without accents so they work with the current ASCII identifier rules. Control flow also accepts `si`/`sino`, `mientras`, `para`/`en`, and `retornar`; values accept `verdadero`, `falso` and `nulo`. `y`, `o` and `no` work as the logical operators `&&`, `||` and `!`. `constante` and `importar` are aliases for `const` and `import`.

## Project manifest

Every CS Web project has a `cs.toml` manifest. The `[project]` section accepts:

```toml
[project]
name = "my-game-tools"
version = "1.2.0"
description = "Reusable tools written in CS"
entry = "src/main.cs"
output = "dist"
public = "public"
port = 3000
```

`name` defaults to the folder name, `version` defaults to `0.1.0`, and `description` is optional. Versions currently use the numeric `MAJOR.MINOR.PATCH` form. Entry, output and public paths must be safe relative paths. This is project metadata only: dependency declarations and package installation are not implemented yet.

## Modules and imports

Split a program into reusable `.cs` files with a top-level import. The file extension is optional when importing a module:

```cs
import "math"
import "helpers/text"

mostrar twice(21)
```

These paths resolve to `math.cs` and `helpers/text.cs`, relative to the file containing the import. A path may also begin with `./`. When the matching `.cs` file does not exist, CS checks whether the path is a directory containing `mod.cs`; this lets a folder act as a module. A direct file takes precedence when both `math.cs` and `math/mod.cs` exist. For example, `import "./math"` can load `math/mod.cs`. Imports are loaded once per namespace, recursively, and must stay inside the allowed source folder. Parent traversal (`../`), absolute paths, circular imports and imports inside functions or control-flow blocks are rejected.

Use `as` (or `como`) to give a module its own namespace. Functions from that module are called with the alias and a dot; calls between functions inside the module are resolved in the same namespace:

```cs
import "math" as mate

mostrar mate.double(21)
```

The module above can define `double` by calling its own `add` function without repeating the alias. Ordinary imports inside an aliased module inherit that module's namespace, so helper functions remain accessible to it. Unaliased imports preserve the existing shared-namespace behavior. The same module can be loaded under two different aliases. Duplicate functions within one namespace are rejected with both source paths.

Import only the functions a file needs with a selective import:

```cs
importar { sumar como add, doble como duplicar } desde "matematicas"

mostrar add(20, 22)
mostrar duplicar(21)
```

Selective imports accept public functions declared by the target module. Rename an imported function locally with `as` (or `como`) without changing its declaration or its internal references. Unselected functions remain unavailable in the importing file. Multiple selected symbols can be renamed independently:

Function visibility is explicit with `public` / `publico` and `private` / `privado`:

```cs
publico funcion doble(valor: number) -> number {
    retornar duplicar(valor)
}

privado funcion duplicar(valor: number) -> number {
    retornar valor * 2
}
```

Functions without a visibility modifier remain public for compatibility with existing CS projects. Private functions can be called by other functions in the same source module, but cannot be imported selectively or referenced through a module alias.

## Variables and constants

CS infers known expression types and supports explicit type annotations. Values without enough static information remain `any`:

```cs
dato nombre = "Ada"
dato count = 6
fijo MAX_USERS = 100
dato active = true
```

Variables can be reassigned. Constants cannot be reassigned or modified through an indexed collection update.

## Type inference and checking

Run `cs check file.cs` to parse and infer the types the compiler can know without executing the program. The checker catches incompatible known operands, non-boolean conditions, invalid array/map index types, unsupported loop sources, built-in argument types and incorrect function argument counts. The same check runs before `cs run` and web builds.

Use explicit declarations and function signatures to enforce contracts before execution:

```cs
dato age: number = 20
fijo name: string = "Ada"
dato scores: array<number> = [10, 20, 30]
dato profile: map<string, any> = {"name": name, "active": true}

fn sum(values: array<number>) -> number {
    total: number = 0
    for value in values {
        total = total + value
    }
    return total
}
```

Supported type names are `number`, `string`, `boolean`, `null`, `any`, `array<T>` and `map<string, T>`. `int`, `integer`, `bool`, `str`, `list` and `object` are accepted aliases. The checker validates initializers, subsequent assignments, indexed collection updates, function arguments and return values. Unannotated parameters remain `any`, but unannotated function return types are inferred from known return expressions, calls to other functions and recursive functions with concrete base cases. Conflicting return paths or a path that may fall through widen to `any`. Pure recursive cycles without a concrete base type remain dynamic. User-defined generic types are not implemented yet.

## Compiler pipeline (experimental)

After parsing and static checking, CS now lowers the source AST into an initial compiler-facing intermediate representation (IR). The IR has explicit nodes for declarations, functions, calls, collections, returns and control-flow blocks. Literal and explicitly annotated types are carried into the IR; unresolved variable, index and function-call types remain `any` at this stage. The CLI still executes the checked AST with the interpreter. This IR is groundwork for future optimization and native code generation, not machine code or a complete SSA representation.

## Helpful error messages

When CS finds a common mistake, it keeps the original error and adds a short `Help:` hint with a suggested correction. For example, using an undefined variable explains that it must be declared first; a type mismatch explains that the values in the operation must be compatible; and an unclosed text string reminds you to add the closing quote.

Lexer and parser errors now include the file, line, column, the relevant source line and a caret pointing to the error. Errors originating in imported files are not shown against the wrong file. Some semantic type-checking and runtime errors still lack exact source spans because AST expressions and statements do not yet retain locations; that is a separate compiler-pipeline improvement.

## Values and operators

Implemented scalar values: signed 64-bit integers, finite decimal numbers, strings, booleans and null. The `number` type covers both integer and decimal values.

Decimal literals use a dot, for example `19.99` or `0.08`. Integers remain exact signed 64-bit values. CS supports mixed integer/decimal arithmetic, comparisons and unary negation. When both operands are integers, addition, subtraction, multiplication and remainder keep their checked integer results. Integer division returns an integer when the division is exact and a decimal when there is a remainder. If either operand is decimal, arithmetic uses 64-bit floating-point numbers.

Implemented operators:

- Arithmetic: `+`, `-`, `*`, `/`, `%`
- Comparison: `==`, `!=`, `<`, `<=`, `>`, `>=`
- Logic: `&&`, `||`, `!`

`+` adds two numbers or joins two strings. Arithmetic checks integer overflow, rejects non-finite decimal results and reports division by zero. Decimal values use binary floating-point precision, so they should not be used for exact financial accounting without an explicit rounding strategy. Array indexes and numeric loop ranges still require integers.

## Arrays

Arrays hold values of mixed types and can be nested:

```cs
scores = [10, 20, 30]
profile_data = ["Ada", true, 36, [1, 2]]

print(scores[0])
print(len(scores))

scores[1] = 25
scores = append(scores, 40)
print(scores)
```

Array indexes start at zero. Negative and out-of-range indexes produce errors. Direct indexed assignment updates the named variable and is rejected for constants.

## Maps

Maps use unique string keys and support nested values:

```cs
user = {
    "name": "Ada",
    "active": true,
    "stats": {
        "wins": 12,
        "rank": "gold"
    }
}

print(user["name"])
print(user["stats"]["wins"])

user["active"] = false
user = set(user, "country", "UK")
```

Map keys must be strings. Duplicate keys are rejected. Map keys are stored and displayed in deterministic alphabetical order.

## Collection helpers

- `len(value)` — number of characters in a string, or number of items in an array/map.
- `append(array, value)` — returns a new array with the value added.
- `get(collection, key)` — reads a value; returns null when it is missing.
- `get(collection, key, fallback)` — returns the fallback when the key/index is missing.
- `set(collection, key, value)` — returns an updated copy of an array/map.
- `remove(collection, key)` — returns a copy with the selected item removed.
- `keys(map)` and `values(map)` — return arrays in deterministic key order.
- `contains(collection, value)` — checks for an array item, map key or string substring.
- `join(array, separator)` — joins an array containing only strings.
- `type(value)` — returns `number`, `string`, `boolean`, `null`, `array` or `map`.
- `range(stop)` — produce integers from zero up to (but not including) `stop`.
- `range(start, stop)` — produce integers from `start` up to (but not including) `stop`.
- `range(start, stop, step)` — use a positive or negative integer step for ascending or descending ranges.
- `reverse(value)` / `invertir(value)` — return an array or Unicode string in reverse order.
- `slice(value, start, end)` / `subarreglo(...)` — return a selected section; `end` is exclusive and may be omitted.
- `sort(array)` / `ordenar(array)` — return a sorted copy of an array containing only numbers or only strings.
- `sum(array)` / `suma(array)` — add numeric items, retaining integer results when possible.
- `average(array)` / `promedio(array)` — calculate the arithmetic mean of a non-empty numeric array.
- `unique(array)` / `unicos(array)` — remove duplicates while preserving first occurrence and original order.

Collection helpers validate argument types and report readable runtime errors. Arrays are limited to 1,000,000 items. Slice indexes are integers; negative indexes count from the end and the end index is exclusive. String reversal and slicing operate on Unicode code points. Sorting accepts homogeneous number or string arrays; sum and average require numeric arrays.

## File and command-line helpers

CS programs can work with UTF-8 text files inside the directory from which `cs run` is launched:

- `read_text(path)` / `leer_texto(path)` — read a text file.
- `write_text(path, content)` / `escribir_texto(...)` — create or replace a text file.
- `append_text(path, content)` / `anexar_texto(...)` — append text to a file.
- `file_exists(path)` / `existe_archivo(path)` — check whether a regular file exists.
- `create_dir(path)` / `crear_carpeta(path)` — create a directory and missing parent directories.
- `list_dir(path)` / `listar_carpeta(path)` — list a directory in sorted order; the path may be omitted to list the workspace root.
- `delete_file(path)` / `eliminar_archivo(path)` — remove a regular file.

Paths must be relative to the workspace. Absolute paths, parent-directory traversal and symbolic links are rejected. File contents are limited to 5 MiB, and directory listings are limited to 10,000 entries. These operations are for text files; binary-file APIs are not implemented yet.

Command-line parameters are available when running a script:

- `args()` / `argumentos()` — return all parameters as an `array<string>`.
- `argc()` / `cantidad_argumentos()` — return the parameter count.
- `arg(index)` / `argumento(index)` — return one parameter, or `null` when the index is out of range.

Use `cs run src/main.cs one two` to pass `one` and `two` to the program.

## Math helpers

Common numeric operations are built into CS:

- `abs(value)` / `absoluto(value)` — absolute value.
- `min(a, b)` / `minimo(a, b)` and `max(a, b)` / `maximo(a, b)` — smaller or larger of two numbers.
- `floor(value)` / `piso(value)` and `ceil(value)` / `techo(value)` — round down or up to an integer.
- `round(value)` / `redondear(value)` — round to the nearest integer.
- `sqrt(value)` / `raiz(value)` — square root; negative inputs are rejected.
- `pow(base, exponent)` / `potencia(...)` — raise a number to a power.
- `clamp(value, minimum, maximum)` / `limitar(...)` — constrain a value to a range.

These helpers validate numeric arguments. Operations that produce a non-finite result or exceed the supported integer range report an error.
## JSON helpers

CS can parse and produce JSON values for APIs, configuration files and data exchange:

- `json_parse(text)` / `parse_json(text)` / `analizar_json(text)` — parse JSON text into CS values.
- `json_stringify(value)` / `to_json(value)` / `a_json(value)` — encode a compact JSON string.
- `json_pretty(value)` / `json_bonito(value)` — encode readable, indented JSON.

JSON objects become CS maps, JSON arrays become CS arrays, and JSON null/boolean/string values keep their corresponding CS types. JSON integers within the signed 64-bit range stay integers; other finite JSON numbers become CS decimals. Object keys are emitted in deterministic order. Invalid JSON, wrong argument types and collections exceeding the safety limit return clear errors.
## Text helpers

CS includes built-in helpers for common string operations. They work with Unicode text and return new values:

- `upper(text)` / `mayusculas(text)` — convert text to uppercase.
- `lower(text)` / `minusculas(text)` — convert text to lowercase.
- `trim(text)` / `recortar(text)` — remove whitespace from the beginning and end.
- `split(text, separator)` / `separar_texto(text, separator)` — return an `array<string>` split by a non-empty separator.
- `replace(text, search, replacement)` / `reemplazar(...)` — replace every occurrence of a non-empty search string.
- `starts_with(text, prefix)` / `empieza_con(...)` — test whether text starts with a prefix.
- `ends_with(text, suffix)` / `termina_con(...)` — test whether text ends with a suffix.

All helpers validate argument types before execution. `split` rejects an empty separator, and `replace` rejects an empty search string. Uppercase/lowercase conversions follow Unicode rules.

## Functions

You can annotate parameters and let CS infer the return type:

```cs
fn sum(a: number, b: number) {
    return a + b
}

let total: number = sum(20, 22)
print(total)
```

CS infers the return type from all known return paths, follows calls to other functions and can resolve recursive functions with a concrete base case. If return paths disagree or execution can reach the end without returning, the result widens to `any`. Unannotated parameters remain dynamic (`any`), so annotate inputs when you want precise inference.

Functions can call other functions and themselves. Function parameters are local to each call.

## Anonymous functions and callbacks

CS supports concise anonymous functions using `fn (...) => expression`. Parameters may include type annotations. Anonymous functions can be stored in variables, called directly, or passed to another function. A function name can also be passed as a callback:

```cs
fn double(value: number) -> number {
    return value * 2
}

triple = fn (value: number) => value * 3
numbers = [1, 2, 3, 4]

print(triple(5))
print(map(numbers, fn (value) => value * 2))
print(map(numbers, double))
print(filter(numbers, fn (value) => value > 2))
print(reduce(numbers, 0, fn (total, value) => total + value))

fn announce(value) {
    print(value)
}
each([7, 8], announce)
```

`map` transforms each item and returns a new array. `filter` keeps items for which the callback returns a boolean `true`. `each` invokes the callback for every item and returns `null`. `reduce` combines the items using an initial value and a callback with two parameters. Their Spanish aliases are `mapear`, `filtrar`, `para_cada` and `reducir`. Anonymous functions capture the surrounding variable values when they are created.

## Conditions

```cs
if logged_in {
    print("Welcome")
} else {
    print("Please sign in")
}
```

Conditions must evaluate to true or false.

## Error handling

Use `try` (`intentar`) with `catch` (`capturar`) to recover from runtime errors without stopping the whole program. The catch variable contains the error message as a string. Add `finally` (`finalmente`) to run cleanup code whether the operation succeeds, fails, or is recovered:

```cs
try {
    let profile = json_parse("{invalid}")
    print(profile)
} catch error {
    print("Could not load profile:")
    print(error)
} finally {
    print("Profile load finished.")
}
```

The `catch` block runs only when the `try` block returns a runtime error. Successful execution skips it. The optional `finally` block always runs after the try/catch sequence, including when `return`, `break`, `continue` or an error is pending. If `finally` completes normally, the earlier result is preserved; a return/control-flow statement or error raised inside `finally` takes priority. Errors raised inside `catch` still pass through `finally` before reaching the caller or an outer handler. The catch variable is local to the catch block. Use `throw value` (`lanzar value`) to raise a custom runtime error. Strings are used as the message directly; other values are converted to text. A thrown error is caught by the nearest enclosing `try` block, or reported to the caller when no handler exists.
## Loops

```cs
count = 0
while count < 3 {
    print(count)
    count = count + 1
}

for i in 3 {
    print(i)
}
```

The `for i in N` form iterates from zero up to, but not including, N. The same `for name in value` syntax iterates array items in order, map keys in alphabetical order, or Unicode characters in a string. Each loop variable is local to the loop. A safety ceiling prevents accidental unbounded loops in this prototype.

Use `break` (`romper`) to exit the nearest loop, or `continue` (`continuar`) to skip to its next iteration. Both work inside `while` and `for`, including nested `if` blocks and nested loops. The checker rejects either keyword outside a loop. Use `for value in range(start, stop, step)` when you need a custom interval. `range` accepts one, two or three integer arguments, excludes the stop value and rejects a zero step.

## Modules and imports

Split code into files and import them with a path relative to the importing file:

```text
src/
├── main.cs
└── math.cs
```

```cs
# src/main.cs
import "math.cs"
print(twice(21))
```

```cs
# src/math.cs
fn twice(value: number) -> number {
    return value * 2
}
```

Imports are loaded once, recursively, before execution. Cyclic imports and files outside the allowed source folder are rejected. The current module system shares a project-wide namespace. Duplicate function names across the loaded program are rejected instead of silently overwriting one another. Selective imports, aliases and package imports are planned later.

## HTML and projects

The web helpers and project commands are documented in [CS Web](CS_WEB.md).

```sh
cs new my-site
cs build my-site
cs dev my-site
```

## CLI

```sh
cs run examples/hello.cs
cs check examples/hello.cs
cs ir examples/hello.cs
cs build-web examples/website.cs
cs --version
```

## Current limitations

CS 0.8.22 is still an interpreter prototype, not a native optimizing compiler. Type checking is conservative: unannotated function parameters and unresolved recursive returns are dynamic, and the import system supports local module aliases, selective function imports and function visibility, but not external packages. Async I/O, HTTP APIs, databases and bot SDKs remain future work.
