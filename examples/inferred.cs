# Return types can be inferred even without an explicit -> annotation.

fn twice(value: number) {
    return value * 2
}

fn greeting(name: string) {
    return message(name)
}

fn message(name: string) {
    return "CS says: " + name
}

fn triangular(value: number) {
    if value <= 0 {
        return 0
    } else {
        return value + triangular(value - 1)
    }
}

print(twice(21))
print(greeting("Hello"))
print(triangular(5))
