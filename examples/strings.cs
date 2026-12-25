# String helpers make common text operations easy to read.
var nombre = "  Ángel "
var saludo = upper(trim(nombre))
var colores = split("rojo,verde,azul", ",")

mostrar saludo
mostrar join(colores, " | ")
mostrar replace("CS es genial", "genial", "poderoso")
mostrar empieza_con(saludo, "ÁNGEL")
