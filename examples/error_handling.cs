# CS can recover from invalid input and keep running.
try {
    var profile = json_parse("{invalid}")
    mostrar profile
} catch error {
    mostrar "Could not load profile."
    mostrar contains(error, "invalid JSON")
}

mostrar "Program continues after recovery."
