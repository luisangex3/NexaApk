# CS language — 0.6

CS source files use the `.cs` extension. The language aims to keep everyday code concise while allowing a future statically typed, optimizing compiler.

## Comments and statements

Use `# comment` or `// comment`. Newlines or semicolons separate statements. Braces group blocks.

## Variables and constants

CS infers known expression types before execution. Values without enough static information, such as unannotated function parameters, remain `any` and are checked at runtime:

```cs
name = "Ada"
count = 6
const MAX_USERS = 100
let active = true
```

Variables can be reassigned. Constants cannot be reassigned or modified through an indexed collection update.

## Type inference and checking

Run `cs check file.cs` to parse and infer the types the compiler can know without executing the program. The checker catches incompatible known operands, non-boolean conditions, invalid array/map index types, unsupported loop sources, built-in argument types and incorrect function argument counts. The same check runs before `cs run` and web builds.

Function parameters are currently inferred as `any` because explicit parameter and return annotations are not implemented yet. This keeps reusable functions flexible while still catching errors in expressions whose types are known. Type inference is a first static-analysis layer, not a complete sound static type system.

## Values and operators

Implemented scalar values: signed 64-bit integers, strings, booleans and null.

Implemented operators:

- Arithmetic: `+`, `-`, `*`, `/`, `%`
- Comparison: `==`, `!=`, `<`, `<=`, `>`, `>=`
- Logic: `&&`, `||`, `!`

`+` adds two integers or joins two strings. Arithmetic is checked for overflow; division by zero is an error.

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

Collection helpers validate argument types and report readable runtime errors. Arrays are limited to 1,000,000 items.

## Functions

```cs
fn sum(a, b) {
    return a + b
}

print(sum(20, 22))
```

Functions can call other functions and themselves. Function parameters are local to each call.

## Conditions

```cs
if logged_in {
    print("Welcome")
} else {
    print("Please sign in")
}
```

Conditions must evaluate to true or false.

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
cs build-web examples/website.cs
cs --version
```

## Current limitations

CS 0.5 is still an interpreter prototype, not a native optimizing compiler. Static type checking, modules/imports, iteration over collections, async I/O, HTTP APIs, databases and bot SDKs are not implemented yet. These remain roadmap items.
