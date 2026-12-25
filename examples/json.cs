# JSON makes it easy to exchange data with web services and tools.
var raw = "{\"name\":\"Angel\",\"active\":true,\"scores\":[10,2.5]}"
var user = json_parse(raw)

mostrar user["name"]
mostrar user["active"]
mostrar user["scores"][1]
mostrar json_stringify(user)
