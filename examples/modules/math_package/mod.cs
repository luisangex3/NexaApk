# A module entry point can import nested modules relative to its own folder.
import "./operations" as operations

funcion double(value: number) -> number {
    retornar operations.times_two(value)
}
