# Guía rápida para aprender CS

CS está pensado para que el código se lea de forma clara. Los archivos del lenguaje usan la extensión .cs.

## 1. Tu primer programa

~~~cs
dato nombre = "Angel"

funcion saludar(persona) {
    mostrar "Hola, " + persona
}

saludar(nombre)
~~~

Guárdalo como hola.cs y ejecútalo con cs run hola.cs.

## 2. Las palabras principales

| Escribe | Para qué sirve |
|---|---|
| dato nombre = valor | Crear una variable que puede cambiar |
| fijo nombre = valor | Crear una constante que no puede cambiar |
| funcion nombre() { } | Crear una función |
| mostrar valor | Mostrar un resultado |
| si condicion { } | Ejecutar código cuando se cumple una condición |
| sino { } | Elegir otra ruta |
| mientras condicion { } | Repetir mientras la condición sea verdadera |
| para item en lista { } | Recorrer una lista |
| retornar valor | Devolver un resultado desde una función |

No necesitas escribir punto y coma al final de cada instrucción. Una línea nueva separa las instrucciones.

## 3. Variables y constantes

~~~cs
dato monedas = 25
monedas = monedas + 5

fijo juego = "Mi aventura"

mostrar monedas
mostrar juego
~~~

CS reconoce automáticamente el tipo de muchos valores. También puedes añadir un tipo cuando quieras dejarlo explícito:

~~~cs
dato edad: number = 18
dato usuario: string = "Angel"
~~~

## 4. Decisiones

~~~cs
dato nivel = 12

si nivel >= 10 {
    mostrar "Puedes entrar"
} sino {
    mostrar "Necesitas subir de nivel"
}
~~~

Puedes combinar condiciones con y, o y no.

## 5. Repeticiones y listas

~~~cs
dato nombres = ["Ana", "Luis", "Angel"]

para nombre en nombres {
    mostrar "Hola, " + nombre
}

dato cuenta = 0
mientras cuenta < 3 {
    mostrar cuenta
    cuenta = cuenta + 1
}
~~~

## 6. Funciones

~~~cs
funcion sumar(a: number, b: number) -> number {
    retornar a + b
}

dato resultado = sumar(10, 5)
mostrar resultado
~~~

Una función permite guardar una tarea con nombre y reutilizarla. Los tipos de parámetros y resultados pueden escribirse explícitamente cuando quieras más comprobaciones.

## 7. Comprobar antes de ejecutar

~~~sh
cs check hola.cs
cs run hola.cs
~~~

- cs check comprueba la sintaxis y los tipos que puede inferir sin ejecutar el programa.
- cs run ejecuta el archivo.

## El estilo recomendado de CS

Para que los proyectos sean fáciles de leer, recomendamos mantener estas palabras como estilo habitual: dato, fijo, funcion, mostrar, si, sino, mientras, para, en y retornar.

Las formas antiguas como let, var, const, fn y print siguen disponibles para no romper programas existentes. No hace falta aprender todos los alias: empieza con el estilo recomendado y úsalo de forma consistente.