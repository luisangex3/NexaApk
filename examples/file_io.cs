# File operations are limited to the directory where CS is run.
write_text("target/cs-runtime-demo.txt", "Hello")
append_text("target/cs-runtime-demo.txt", " CS")
mostrar read_text("target/cs-runtime-demo.txt")
mostrar file_exists("target/cs-runtime-demo.txt")
mostrar eliminar_archivo("target/cs-runtime-demo.txt")
mostrar file_exists("target/cs-runtime-demo.txt")
