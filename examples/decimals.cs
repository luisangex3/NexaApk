# Decimal values work together with integers and keep CS syntax simple.
funcion precio_con_impuesto(precio: number, tasa: number) {
    retornar precio * (1 + tasa)
}

var total = precio_con_impuesto(19.99, 0.08)
mostrar total
mostrar 5 / 2
mostrar 12 / 4
mostrar type(total)
