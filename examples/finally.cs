try {
    print("work")
} catch error {
    print(error)
} finally {
    print("success cleanup")
}

try {
    throw "custom failure"
} catch error {
    print("caught " + error)
} finally {
    print("error cleanup")
}
