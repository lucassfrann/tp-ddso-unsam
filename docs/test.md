# Cómo probar la aplicación

Guía de pruebas manuales del camino feliz y de los errores principales. Los endpoints están en [api.md](api.md). Todas las salidas de abajo son las reales de la aplicación.

## 0. Levantar la app

Requiere JDK 21 (ver el README para el toolchain de Maven).

```bash
./mvnw spring-boot:run
```

Queda en `http://localhost:8080`, perfil `local`, con H2 en memoria: **cada arranque empieza vacío**, por eso los ids de esta guía son 1, 2, etc. Si el puerto está ocupado, agregá `-Dspring-boot.run.arguments=--server.port=8081` y cambiá la URL.

Sin `TELEGRAM_BOT_TOKEN` la app arranca igual; el bot queda apagado (ver sección 3).

## 1. Camino feliz: crear tag → pieza → digitalización → asignar tag → buscar

**1.1. Crear un tag** (el conjunto de tags se administra por API; una digitalización solo puede usar tags que ya existen).

```bash
curl -i -X POST http://localhost:8080/tags \
  -H "Content-Type: application/json" \
  -d '{"name":"photo"}'
```

`201 Created`

```json
{"id":1,"name":"photo"}
```

**1.2. Crear una pieza.** La fecha de carga (`loadDate`) la pone el sistema.

```bash
curl -i -X POST http://localhost:8080/pieces \
  -H "Content-Type: application/json" \
  -d '{"name":"Family photo","description":"Black and white"}'
```

`201 Created`

```json
{"id":1,"name":"Family photo","description":"Black and white","loadDate":"2026-11-28"}
```

(`loadDate` es la fecha de hoy.)

**1.3. Agregar una digitalización a la pieza.**

```bash
curl -i -X POST http://localhost:8080/pieces/1/digitalizations \
  -H "Content-Type: application/json" \
  -d '{"url":"https://example.com/a.jpg","description":"Front side"}'
```

`201 Created`

```json
{"id":1,"pieceId":1,"url":"https://example.com/a.jpg","description":"Front side","tags":[]}
```

**1.4. Asignar el tag a la digitalización.**

```bash
curl -i -X POST http://localhost:8080/digitalizations/1/tags \
  -H "Content-Type: application/json" \
  -d '{"tagId":1}'
```

`200 OK`

```json
{"id":1,"pieceId":1,"url":"https://example.com/a.jpg","description":"Front side","tags":["photo"]}
```

Repetir el mismo pedido devuelve `200` con el mismo resultado: el tag no se duplica.

**1.4 bis. Ver la pieza con sus digitalizaciones.**

```bash
curl -i http://localhost:8080/pieces/1
```

`200 OK`

```json
{"id":1,"name":"Family photo","description":"Black and white","loadDate":"2026-11-28","digitalizations":[{"id":1,"pieceId":1,"url":"https://example.com/a.jpg","description":"Front side","tags":["photo"]}]}
```

Una pieza sin digitalizaciones devuelve `"digitalizations":[]`, y una que no existe (`GET /pieces/99`) da `404` `{"error":"Piece not found: 99"}`.

**1.5. Buscar.**

```bash
# por tag
curl -i "http://localhost:8080/pieces/search?tags=photo"
# por nombre (contiene, sin distinguir mayúsculas)
curl -i "http://localhost:8080/pieces/search?name=family"
# por descripción (de la pieza o de alguna de sus digitalizaciones)
curl -i "http://localhost:8080/pieces/search?description=front"
```

Las tres devuelven `200 OK` con la pieza:

```json
[{"id":1,"name":"Family photo","description":"Black and white","loadDate":"2026-11-28"}]
```

Otros filtros: `from` y `to` (formato `AAAA-MM-DD`, sobre la fecha de carga), varios tags separados por coma (`tags=photo,family`: la pieza tiene que tener todos), `page` (desde 0, por defecto 0) y `size` (por defecto 20, máximo 50). Una búsqueda sin coincidencias devuelve `200` con `[]`.

## 2. Errores

| Qué probamos | Pedido | Resultado |
|---|---|---|
| Borrar un tag **en uso** | `curl -i -X DELETE http://localhost:8080/tags/1` | `409` `{"error":"The tag is in use and cannot be deleted"}` |
| Nombre de tag repetido (sin distinguir mayúsculas) | `POST /tags` con `{"name":"PHOTO"}` | `409` `{"error":"A tag named 'PHOTO' already exists"}` |
| Pieza sin nombre | `POST /pieces` con `{"name":" "}` | `400` `{"error":"The piece name is required"}` |
| URL inválida | `POST /pieces/1/digitalizations` con `{"url":"ftp://x","description":"x"}` | `400` `{"error":"The digitalization URL must be a valid http or https URL"}` |
| URL demasiado larga (más de 2048 caracteres) | `POST /pieces/1/digitalizations` con `{"url":"https://example.com/aaa…","description":"Long URL"}` y una URL de 2049 caracteres | `400` `{"error":"The digitalization URL must be at most 2048 characters"}` (con 2048 da `201`) |
| Digitalización sin descripción | `POST /pieces/1/digitalizations` con `{"url":"https://example.com/b.jpg"}` | `400` `{"error":"The digitalization description is required"}` |
| Pieza inexistente | `POST /pieces/99/digitalizations` | `404` `{"error":"Piece not found: 99"}` |
| Tag inexistente al asignar | `POST /digitalizations/1/tags` con `{"tagId":99}` | `404` `{"error":"Tag not found: 99"}` |
| Falta `tagId` al asignar | `POST /digitalizations/1/tags` con `{}` | `400` `{"error":"tagId is required"}` |
| JSON mal formado o de otro tipo | `POST /digitalizations/1/tags` con `{"tagId":"abc"}` (o sin body) | `400` `{"error":"Malformed or missing request body"}` |
| Parámetro con valor inválido | `GET /pieces/search?page=x` | `400` `{"error":"Invalid value for parameter 'page'"}` |
| Método no soportado | `curl -i -X PATCH http://localhost:8080/tags/1` | `405`, header `Allow: DELETE,PUT`, `{"error":"Method PATCH is not supported here"}` |
| Ruta inexistente | `curl -i http://localhost:8080/no-existe` | `404` `{"error":"Not found: /no-existe"}` |
| Rango de fechas invertido | `GET /pieces/search?from=2030-01-01&to=2020-01-01` | `400` `{"error":"The search date range is invalid: 'from' must not be after 'to'"}` |
| Tamaño de página fuera de rango | `GET /pieces/search?size=100` | `400` `{"error":"The page must be >= 0 and the size must be between 1 and 50"}` |

**Renombrar y borrar un tag que no está en uso:**

```bash
curl -i -X POST http://localhost:8080/tags -H "Content-Type: application/json" -d '{"name":"temp"}'
# 201 {"id":2,"name":"temp"}
curl -i -X PUT http://localhost:8080/tags/2 -H "Content-Type: application/json" -d '{"name":"temporal"}'
# 200 {"id":2,"name":"temporal"}
curl -i -X DELETE http://localhost:8080/tags/2
# 204 (sin cuerpo)
curl -i http://localhost:8080/tags
# 200 [{"id":1,"name":"photo"}]
```

**Sacar un tag de una digitalización y después borrarlo** (con los datos del camino feliz, el tag 1 está asignado a la digitalización 1):

```bash
curl -i -X DELETE http://localhost:8080/digitalizations/1/tags/1
# 200 {"id":1,"pieceId":1,"url":"https://example.com/a.jpg","description":"Front side","tags":[]}
curl -i -X DELETE http://localhost:8080/digitalizations/1/tags/1
# 200 (igual: sacar un tag que ya no está no cambia nada)
curl -i -X DELETE http://localhost:8080/digitalizations/1/tags/99
# 404 {"error":"Tag not found: 99"}
curl -i -X DELETE http://localhost:8080/tags/1
# 204 (ya no está en uso; antes de sacarlo daba 409)
```

## 3. Bot de Telegram

El bot es la cara del consultante: busca con el mismo `SearchService` que la API.

**Preparación** (una sola vez):

1. En Telegram, hablá con [@BotFather](https://t.me/BotFather), creá un bot con `/newbot` y copiá el token.
2. Exportá el token como variable de entorno. **No lo escribas en ningún archivo del repo.**

```bash
export TELEGRAM_BOT_TOKEN="<el token que te dio BotFather>"
./mvnw spring-boot:run
```

Con el bot andando no se loguea `Telegram bot disabled`. Cargá primero los datos del camino feliz (sección 1) así hay algo para buscar.

**Probar en el chat con el bot:**

| Escribís | Esperado |
|---|---|
| `/start` o `/help` | Ayuda con los comandos. |
| `/buscar family` | `Resultados (página 1):` y la pieza `#1 · Family photo`, su descripción, `Cargada: <fecha>` y `Detalle: /ver_1`. |
| `/ver_1` (o tocar el link en los resultados, o `/ver 1`) | `#1 · Family photo`, la descripción, `Cargada: <fecha>` y `Digitalizaciones (1):` con `1. Front side`, la URL y `Tags: photo`. |
| `/ver 99` | `No existe la pieza #99.` |
| `/ver abc` | `Usá /ver seguido del número de la pieza, por ejemplo /ver 12.` |
| `/tag photo` | La misma pieza (tiene una digitalización con el tag `photo`). |
| `/tag photo, family` | Sin resultados: la pieza tiene `photo` pero no `family`. Responde `No hay resultados.` |
| `/buscar nada` | `No hay resultados.` |
| `hola` | `No entendí.` y la ayuda. |

**Probar «Ver más»:** se muestran 10 resultados por página y el botón aparece solo si la página vino llena. Cargá 11 piezas y buscá algo que todas tengan:

```bash
for i in $(seq 1 11); do
  curl -s -X POST http://localhost:8080/pieces -H "Content-Type: application/json" \
    -d "{\"name\":\"Carta $i\",\"description\":\"Carta de prueba\"}" > /dev/null
done
```

En el chat, `/buscar carta` muestra 10 piezas y el botón **Ver más**; al tocarlo llega la página 2 con la pieza restante.

Para apagar el bot, cortá la app y no exportes el token. Si había un pedido de long polling en curso, apagar puede tardar hasta ~35 s.
