# Public functions form the module API. Private helpers stay internal.
publico funcion sumar(a: number, b: number) -> number {
    retornar a + b
}

privado funcion duplicar(valor: number) -> number {
    retornar valor * 2
}

publico funcion doble(valor: number) -> number {
    retornar duplicar(valor)
}

publico funcion restar(a: number, b: number) -> number {
    retornar a - b
}
