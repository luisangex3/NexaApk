# Separate selective imports from one module compose into one local API.
importar { sumar } desde "math_api"
importar { doble } desde "math_api"

mostrar sumar(20, 22)
mostrar doble(21)
