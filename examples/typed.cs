# Explicit types and typed function signatures in CS 0.8.

const site_name: string = "CS 0.8"
let age: number = 20
let active: boolean = true
let scores: array<number> = [10, 20, 30]
let profile: map<string, any> = {
    "name": "Angel",
    "active": active,
    "age": age
}

fn sum(values: array<number>) -> number {
    let total: number = 0
    for value in values {
        total = total + value
    }
    return total
}

fn greeting(name: string) -> string {
    return "Hello, " + name
}

print(site_name)
print(sum(scores))
print(greeting(profile["name"]))
