# Ejemplo de sintaxis en español de CS.
constante activo = verdadero
var cuenta = 0

mientras cuenta < 2 y activo {
    si no falso {
        mostrar cuenta
    } sino {
        imprimir "desactivado"
    }
    cuenta = cuenta + 1
}

para indice en 2 {
    mostrar indice
}

funcion doble(valor: number) -> number {
    retornar valor * 2
}

mostrar doble(21)
