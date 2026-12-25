# CS language — 0.2 specification

CS source files use the \`.cs\` extension. The language aims to keep everyday code concise while allowing a future statically typed, optimizing compiler.

## Comments and statements

Use \`# comment\` or \`// comment\`. Newlines or semicolons separate statements. Braces group blocks.

## Variables and constants

Types are inferred in the initial prototype:

\`\`\`cs
name = "Ada"
count = 6
const MAX_USERS = 100
let active = true
\`\`\`

Variables can be reassigned. Constants cannot.

## Values and operators

Implemented values: signed 64-bit integers, strings, booleans and null.

Implemented operators:
- Arithmetic: \`+\`, \`-\`, \`*\`, \`/\`, \`%\`
- Comparison: \`==\`, \`!=\`, \`<\`, \`<=\`, \`>\`, \`>=\`
- Logic: \`&&\`, \`||\`, \`!\`

\`+\` adds two integers or joins two strings. Arithmetic is checked for overflow; division by zero is an error.

## Functions

\`\`\`cs
fn sum(a, b) {
    return a + b
}

print(sum(20, 22))
\`\`\`

Functions can call other functions and themselves. Function parameters are local to each call.

## Conditions

\`\`\`cs
if logged_in {
    print("Welcome")
} else {
    print("Please sign in")
}
\`\`\`

Conditions must evaluate to true or false.

## Loops

\`\`\`cs
count = 0
while count < 3 {
    print(count)
    count = count + 1
}

for i in 3 {
    print(i)
}
\`\`\`

The \`for i in N\` form iterates from zero up to, but not including, N. A safety ceiling prevents accidental unbounded loops in this prototype.

## CLI

\`\`\`sh
cs run examples/hello.cs
cs check examples/hello.cs
cs --version
\`\`\`

## Current limitations

The 0.2 implementation is an interpreter prototype, not yet a native optimizing compiler. It does not yet implement modules, arrays, static type checking, async I/O, networking, web frameworks, database drivers or bot SDKs. These are roadmap items, not available language features yet.
