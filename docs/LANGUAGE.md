# CS language — initial specification

This document describes the deliberately small 0.1 language subset. The syntax is expected to evolve before 1.0.

## Source files

CS source files use the `.cs` extension. A hash (`#`) starts a comment through the end of the line. Newlines and semicolons separate statements.

## Values

The first prototype supports:
- Signed 64-bit integer literals, such as `42`
- UTF-8 string literals in double quotes
- Variables created by assignment

## Statements

```cs
user = "Ada"
count = 6
print(user)
print(count + 1)
```

## Expressions

Version 0.1 supports values, variable references and the `+` operator. Addition accepts two integers or concatenates two strings. Mixing types is a runtime error.

## Current limitations

No functions, imports, types, collections, conditionals, loops, async tasks, networking or native code generation are implemented yet. They are planned and must not be assumed to work until implemented and tested.
