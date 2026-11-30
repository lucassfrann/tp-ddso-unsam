# Arquitectura

Monolito Spring Boot (Java 21, una sola base H2) organizado en las **cuatro capas de Fowler** vistas en la materia: Presentación → Service → Dominio → Fuente de datos. Cada capa depende solo de las de abajo; el Service usa el Dominio y los Repositorios. Paquete raíz: `ar.edu.unsam.ddso.tp`.

Grupo Los Clauditos: Nico, Demian, Gaby y Lucas.

## Actores y alcance

El sistema digitaliza material físico, lo cataloga con tags administrables y permite buscar **piezas**. Digitalización, Catalogación y Disponibilización son APIs (sin pantallas); la única cara de usuario es un bot de Telegram.

- **Administrador:** mantiene el conjunto de tags por la API de tags (no hay autenticación).
- **Operador:** da de alta piezas y digitalizaciones y las cataloga por API.
- **Consultante:** busca piezas desde Telegram (o por `GET /pieces/search`). Telegram es la Vista prestada: dibuja el chat y el handler decide qué mostrar.

**Dentro del alcance:** alta de pieza (con fecha de carga) y de digitalizaciones (URL válida + descripción); tags sobre digitalizaciones, con un conjunto editable en runtime, nombre único, renombre por id y sin borrar un tag en uso (409); búsqueda de piezas resuelta en el Repository (filtros, `DISTINCT`, paginación); bot con long polling y token en variable de entorno.

**Fuera del alcance:** pantallas, autenticación, repetir la solución de ISW1, Clean Architecture como estructura y los extras (Render + Postgres, OCR, batch CSV).

```mermaid
flowchart TB
    cliente(["Cliente HTTP (curl, Postman)"])
    tg(["Telegram (Vista prestada)"])

    subgraph PRES["Presentación (controller, controller.telegram, GlobalExceptionHandler)"]
        direction LR
        PC[PieceController]
        DC[DigitalizationController]
        TC[TagController]
        SC[SearchController]
        GEH["GlobalExceptionHandler"]
        TPO["TelegramPoller"]
        TCL["TelegramClient"]
        TH["TelegramSearchHandler"]
    end

    subgraph SERV["Service (service) + DTOs (dto)"]
        direction LR
        PS[PieceService]
        DS[DigitalizationService]
        TS[TagService]
        SS[SearchService]
    end

    subgraph DOM["Dominio (model, model.exceptions)"]
        direction LR
        P[Piece]
        D[Digitalization]
        T[Tag]
        CR[PieceSearchCriteria]
    end

    subgraph DATOS["Fuente de datos (repository)"]
        direction LR
        PR["PieceRepository"]
        DR["DigitalizationRepository"]
        TR["TagRepository"]
    end

    BD[("H2 en memoria")]

    cliente --> PC & DC & TC & SC
    tg <--> TCL
    TPO --> TCL
    TPO --> TH
    PC --> PS
    DC --> DS
    TC --> TS
    SC --> SS
    TH --> SS
    TH --> PS
    PS --> P
    DS --> D
    DS --> T
    TS --> T
    SS --> CR
    PS --> PR
    DS --> PR & DR & TR
    TS --> TR
    SS --> PR
    PR & DR & TR --> BD
```

Los controllers y el handler del bot **solo reciben y devuelven DTOs**: el Service traduce DTO ↔ dominio. Las entidades no salen de la capa de Service.

## Qué hay en cada capa

| Capa | Clases | Responsabilidad |
|---|---|---|
| Presentación | `PieceController`, `DigitalizationController`, `TagController`, `SearchController` | Recibir HTTP, devolver el código de estado, delegar en el Service. Sin lógica de negocio. |
| Presentación (bot) | `TelegramPoller`, `TelegramClient`, `TelegramSearchHandler`, `TelegramReply`, `TelegramConfig` | Es la «cara» del consultante, igual que un controller. `TelegramPoller` pregunta a Telegram por mensajes nuevos (long polling), `TelegramSearchHandler` convierte el comando en un `SearchRequestDTO` (o, con `/ver`, en un id de pieza) y formatea la respuesta, `TelegramClient` habla con la API de Telegram. |
| Presentación (errores) | `GlobalExceptionHandler` | Traduce excepciones a HTTP: `DomainException` 400, `TagInUseException` y `TagNameAlreadyExistsException` 409, `ResourceNotFoundException` 404, `InvalidRequestException` 400 (pedido incompleto, como un `tagId` faltante). También los errores de Spring: body ilegible o parámetro inválido 400, ruta inexistente 404, método no soportado 405 (con `Allow`), `Content-Type` no soportado 415; el resto, 500 con mensaje fijo y el stack en el log. Cuerpo `{"error": "..."}` siempre, sin mensajes internos. |
| Service | `PieceService`, `DigitalizationService`, `TagService`, `SearchService` | Orquestar un caso de uso: buscar en el Repository, llamar a la entidad, guardar, armar el DTO. Responde 404 cuando algo no existe. |
| Dominio | `Piece`, `Digitalization`, `Tag`, `PieceSearchCriteria` y las excepciones de `model.exceptions` | Reglas de negocio. Ver [dominio.md](dominio.md). |
| Fuente de datos | `PieceRepository`, `DigitalizationRepository`, `TagRepository` | Persistir y consultar. La búsqueda de piezas (filtros, sin duplicados, paginación) se resuelve en la base en la implementación JPA (`PieceRepositoryJpa`). `PieceRepositoryEnMemoria` filtra en memoria. |

## Repositorios: interfaz + dos implementaciones

Cada repositorio es una **interfaz** del dominio con dos implementaciones, elegidas por perfil de Spring:

| Implementación | Perfil | Para qué |
|---|---|---|
| `*RepositoryJpa` (Spring Data JPA) | `local`, `prod` | La app real, con H2. |
| `*RepositoryEnMemoria` | `test` | Tests unitarios sin base. |

Los Service dependen de la interfaz, nunca de JPA. El perfil por defecto es `local` (`spring.profiles.active=local`).

## Bot de Telegram

- El bot usa **long polling**: la app le pregunta a Telegram, así que alcanza con correrla local, sin URL pública.
- `TelegramPoller` solo existe en `local` y `prod`, y solo trabaja si está definida la variable de entorno `TELEGRAM_BOT_TOKEN`. Sin token, la app arranca igual y el bot queda apagado (loguea una vez `Telegram bot disabled`).
- El handler no guarda estado por chat: el botón «Ver más» lleva la búsqueda entera en su `callback_data`.
- Busca con el mismo `SearchService` que la API REST, así que ambos entran por el mismo camino.
- `/ver 12` (o `/ver_12`, que Telegram muestra como link) muestra el detalle de una pieza con sus digitalizaciones y tags, con el mismo `PieceService` que `GET /pieces/{id}`. Cada resultado de `/buscar` y `/tag` trae su `Detalle: /ver_<id>`.

## Decisiones

| Decisión | Por qué |
|---|---|
| Monolito, H2 en local | Lo pide la consigna. Postgres + Render es extra. |
| Cuatro capas de Fowler | Lo pide la consigna (acuerdo del grupo del 09/11/2026). Clean Architecture queda como teoría comparativa. |
| Presentación y bot solo con DTOs; el Service traduce DTO ↔ dominio | Clase de Introducción. Controllers y handler nunca reciben ni devuelven entidades. |
| Comportamiento en las entidades (`addDigitalization`, `tagWith`, `rename`, `assertCanBeDeleted`) | Evitar el dominio anémico. |
| Tag en uso: el Service pregunta al Repository y llama `assertCanBeDeleted(inUse)` → 409; inexistente → 404 | La regla es de dominio; el «no está» es orquestación. Mismo patrón para el nombre de tag repetido. |
| Fecha de la pieza = fecha de carga, asignada por el sistema | La consigna no aclara qué fecha usar; tomamos la de carga (acuerdo del 23/11/2026). |
| Búsqueda con rango de fechas, *contains*, descripción en pieza y digitalizaciones, tags con AND, `DISTINCT` + paginación en la base | La consigna pide asumir muchas piezas. |
| Long polling; `/buscar`, `/tag`, «Ver más» y `/ver`; token en variable de entorno | Demo local sin URL pública. El webhook solo tendría sentido con el extra de Render. |
| Sin autenticación | La consigna no pide login. |
| Tests unitarios de Service con Mockito, sin Spring | Lo pide la consigna y es el estilo de la clase de testing. |
