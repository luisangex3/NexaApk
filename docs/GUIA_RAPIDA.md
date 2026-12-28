# Guía rápida para aprender CS

CS está pensado para que el código se lea de forma clara. Los archivos del lenguaje usan la extensión .cs. También puedes usar comandos de terminal en español.

## 1. Tu primer programa

~~~cs
dato nombre = "Angel"

funcion saludar(persona) {
    mostrar "Hola, " + persona
}

saludar(nombre)
~~~

Guárdalo como hola.cs y ejecútalo con cs ejecutar hola.cs. También puedes escribir cs aprender para ver una lección rápida en la terminal.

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

## 6. Configurar tu proyecto

Al crear un proyecto, CS genera un archivo `cs.toml`:

~~~toml
[project]
name = "mi-juego"
version = "1.0.0"
description = "Mi primer proyecto"
entry = "src/main.cs"
output = "dist"
public = "public"
port = 3000
~~~

Cambia el nombre, la versión y la descripción según tu proyecto. La versión usa tres números separados por puntos, como `1.0.0`. Por ahora estos campos guardan la identidad del proyecto; todavía no instalan bibliotecas externas.

## 7. Módulos: separar tu código

Puedes guardar funciones en otros archivos y reutilizarlas:

~~~text
mi_proyecto/
├── main.cs
└── math.cs
~~~

En `math.cs`:

~~~cs
funcion duplicar(numero) {
    retornar numero * 2
}
~~~

En `main.cs`:

~~~cs
import "math"
mostrar duplicar(21)
~~~

La extensión `.cs` es opcional en la importación. También puedes usar rutas como `import "utilidades/texto"`. Los módulos se resuelven desde la carpeta del archivo que los importa.

## 8. Funciones

~~~cs
funcion sumar(a: number, b: number) -> number {
    retornar a + b
}

dato resultado = sumar(10, 5)
mostrar resultado
~~~

Una función permite guardar una tarea con nombre y reutilizarla. Los tipos de parámetros y resultados pueden escribirse explícitamente cuando quieras más comprobaciones.

## 9. Comprobar antes de ejecutar

~~~sh
cs revisar hola.cs
cs ejecutar hola.cs
~~~

- cs revisar comprueba la sintaxis y los tipos que puede inferir sin ejecutar el programa.
- cs ejecutar ejecuta el archivo.

También funcionan los comandos originales en inglés: cs check y cs run.

## El estilo recomendado de CS

Para que los proyectos sean fáciles de leer, recomendamos mantener estas palabras como estilo habitual: dato, fijo, funcion, mostrar, si, sino, mientras, para, en y retornar.

Las formas antiguas como let, var, const, fn y print siguen disponibles para no romper programas existentes. No hace falta aprender todos los alias: empieza con el estilo recomendado y úsalo de forma consistente.

### Seguridad de nombres entre módulos

Los imports sin alias comparten un espacio de nombres. Si dos archivos declaran una función con el mismo nombre dentro del mismo espacio, CS detiene la carga y muestra un error claro en lugar de reemplazar silenciosamente una función. Los alias permiten separar módulos y evitar esas colisiones.


### Alias de módulos

Puedes dar un alias a un módulo y llamar a sus funciones con ese nombre:

~~~cs
importar "matematicas" como mate
mostrar mate.sumar(20, 22)
~~~

Dentro del módulo, sus propias funciones y las funciones de sus imports internos también se resuelven dentro del alias. Los imports sin alias siguen usando el espacio de nombres compartido de antes. Las importaciones selectivas y la visibilidad pública/privada todavía no están implementadas.
