fn double(value: number) -> number {
    return value * 2
}

fn announce(value) {
    print(value)
}

triple = fn (value: number) => value * 3
numbers = [1, 2, 3, 4]

print(triple(5))
print(map(numbers, fn (value) => value * 2))
print(map(numbers, double))
print(filter(numbers, fn (value) => value > 2))
print(reduce(numbers, 0, fn (total, value) => total + value))
each([7, 8], announce)
print(type(triple))
