# Ranges support custom bounds and ascending or descending steps.
mostrar range(5)
mostrar range(2, 8, 2)
mostrar range(5, -1, -2)

var suma = 0
para numero en range(2, 8, 2) {
    suma = suma + numero
}
mostrar suma
