# Raise errors that are caught by the nearest try block.
try {
    throw "custom failure"
} catch error {
    mostrar "Caught: " + error
}

try {
    lanzar 42
} capturar mensaje {
    mostrar "Number error: " + mensaje
}

mostrar "Program continues"
