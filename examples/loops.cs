# break and continue control nested loops in CS.
var total = 0

para numero en 6 {
    si numero == 1 {
        continuar
    }
    si numero == 4 {
        romper
    }
    total = total + numero
}

mostrar total
