# Recover from a runtime error and keep running the program.
var resultado = ""

intentar {
    valor = 10 / 0
    resultado = "La operacion funciono"
} capturar error {
    resultado = "Recuperado: " + error
}

mostrar resultado

intentar {
    lanzar "fallo personalizado"
} capturar problema {
    mostrar problema
}

mostrar "El programa continua"
