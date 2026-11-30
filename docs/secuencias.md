# Diagramas de secuencia

Cada participante lleva entre corchetes su capa de Fowler: **Presentación**, **Service**, **Dominio** o **Fuente de datos**. Los errores se muestran como `alt`.

## 1. Alta de una digitalización

`POST /pieces/{pieceId}/digitalizations` con `{"url": "...", "description": "..."}`.

```mermaid
sequenceDiagram
    actor Op as Operador
    participant C as DigitalizationController [Presentación]
    participant S as DigitalizationService [Service]
    participant PR as PieceRepository [Fuente de datos]
    participant P as Piece [Dominio]
    participant D as Digitalization [Dominio]
    participant DR as DigitalizationRepository [Fuente de datos]

    Op->>C: POST /pieces/1/digitalizations {url, description}
    C->>S: create(pieceId, DigitalizationCreateRequestDTO)
    S->>PR: findById(pieceId)
    alt la pieza no existe
        S-->>C: ResourceNotFoundException
        C-->>Op: 404 {"error": "Piece not found: ..."}
    end
    S->>P: addDigitalization(url, description)
    P->>D: create(piece, url, description)
    alt URL no http/https o descripción vacía
        D-->>S: DomainException
        S-->>C: (la excepción sube)
        C-->>Op: 400 {"error": "..."}
    end
    D-->>P: digitalization
    P-->>S: digitalization
    S->>DR: save(digitalization)
    S-->>C: DigitalizationResponseDTO
    C-->>Op: 201 {id, pieceId, url, description, tags: []}
```

## 2. Asignar un tag a una digitalización

`POST /digitalizations/{id}/tags` con `{"tagId": 1}`. El tag tiene que existir: se elige del conjunto administrado.

```mermaid
sequenceDiagram
    actor Op as Operador
    participant C as DigitalizationController [Presentación]
    participant S as DigitalizationService [Service]
    participant DR as DigitalizationRepository [Fuente de datos]
    participant TR as TagRepository [Fuente de datos]
    participant D as Digitalization [Dominio]

    Op->>C: POST /digitalizations/1/tags {tagId: 1}
    C->>S: tagWith(digitalizationId, DigitalizationTagRequestDTO)
    S->>DR: findById(digitalizationId)
    alt la digitalización no existe
        C-->>Op: 404 {"error": "Digitalization not found: ..."}
    end
    alt tagId ausente
        S-->>C: ResourceNotFoundException
        C-->>Op: 404 {"error": "Tag not found: null"}
    end
    S->>TR: findById(tagId)
    alt tag inexistente
        S-->>C: ResourceNotFoundException
        C-->>Op: 404 {"error": "Tag not found: ..."}
    end
    S->>D: tagWith(tag)
    Note over D: no duplica un tag que ya tiene
    S->>DR: save(digitalization)
    S-->>C: DigitalizationResponseDTO
    C-->>Op: 200 {id, pieceId, url, description, tags: ["photo"]}
```

## 3. Búsqueda de piezas por la API

`GET /pieces/search?name=&description=&from=&to=&tags=&page=&size=`. Todos los filtros son opcionales.

```mermaid
sequenceDiagram
    actor Co as Consultante
    participant C as SearchController [Presentación]
    participant S as SearchService [Service]
    participant K as PieceSearchCriteria [Dominio]
    participant PR as PieceRepository [Fuente de datos]
    participant BD as H2

    Co->>C: GET /pieces/search?tags=photo&page=0&size=20
    C->>S: search(SearchRequestDTO)
    S->>K: new PieceSearchCriteria(...)
    alt rango de fechas inválido o página/tamaño fuera de rango
        K-->>S: DomainException
        C-->>Co: 400 {"error": "..."}
    end
    K-->>S: criteria normalizado
    S->>PR: search(criteria)
    PR->>BD: consulta con filtros, sin duplicados, paginada
    BD-->>PR: piezas de la página
    PR-->>S: List de Piece
    S-->>C: List de PieceResponseDTO
    C-->>Co: 200 [{id, name, description, loadDate}]
```

## 4. Búsqueda desde el bot de Telegram (`/buscar`)

El consultante escribe `/buscar familia` en el chat. El bot usa **el mismo** `SearchService` que la API.

```mermaid
sequenceDiagram
    actor Co as Consultante
    participant TG as Telegram (Vista prestada)
    participant PO as TelegramPoller [Presentación]
    participant CL as TelegramClient [Presentación]
    participant H as TelegramSearchHandler [Presentación]
    participant S as SearchService [Service]
    participant K as PieceSearchCriteria [Dominio]
    participant PR as PieceRepository [Fuente de datos]

    Co->>TG: /buscar familia
    loop cada segundo (long polling)
        PO->>CL: getUpdates(offset)
        CL->>TG: getUpdates
        TG-->>CL: mensajes nuevos
        CL-->>PO: List de Update
    end
    PO->>H: handleText(chatId, "/buscar familia")
    Note over H: arma SearchRequestDTO(name="familia", page=0, size=10)
    H->>S: search(SearchRequestDTO)
    S->>K: new PieceSearchCriteria(...)
    alt DomainException en el constructor
        K-->>S: DomainException
        S-->>H: la excepción sube, sin lista
        H-->>PO: TelegramReply "No pude hacer esa búsqueda..."
    else criterios válidos
        K-->>S: criteria
        S->>PR: search(criteria)
        PR-->>S: List de Piece
        S-->>H: List de PieceResponseDTO
        alt sin resultados
            H-->>PO: TelegramReply "No hay resultados."
        else hay resultados
            H-->>PO: TelegramReply (texto + botón «Ver más» si la página está llena)
        end
    end
    PO->>CL: sendMessage(chatId, reply)
    CL->>TG: sendMessage
    TG-->>Co: Resultados (página 1): #id · nombre ...
```

«Ver más» es un `callback_query` con la búsqueda y la página siguiente en el propio botón (`more|b|1|familia`): el handler repite la búsqueda con esa página, sin guardar nada por chat. `/tag foto, familia` sigue el mismo camino pero filtra por tags.

## 5. Detalle de una pieza desde el bot (`/ver`)

El consultante toca `/ver_12` en los resultados de una búsqueda (o escribe `/ver 12`). El bot usa **el mismo** `PieceService` que `GET /pieces/{id}`. El long polling es igual que en el §4.

```mermaid
sequenceDiagram
    actor Co as Consultante
    participant TG as Telegram (Vista prestada)
    participant PO as TelegramPoller [Presentación]
    participant H as TelegramSearchHandler [Presentación]
    participant S as PieceService [Service]
    participant PR as PieceRepository [Fuente de datos]
    participant P as Piece [Dominio]

    Co->>TG: /ver_12
    PO->>TG: getUpdates (vía TelegramClient)
    TG-->>PO: mensaje nuevo
    PO->>H: handleText(chatId, "/ver_12")
    alt el id no es un número positivo
        H-->>PO: TelegramReply "Usá /ver seguido del número de la pieza..."
    end
    H->>S: findById(12)
    S->>PR: findById(12)
    alt la pieza no existe
        S-->>H: ResourceNotFoundException
        H-->>PO: TelegramReply "No existe la pieza #12."
    end
    PR-->>S: Piece
    S->>P: getDigitalizations() y sus tags (dentro de la transacción)
    S-->>H: PieceDetailResponseDTO
    Note over H: texto plano: datos de la pieza y cada digitalización con URL y tags
    H-->>PO: TelegramReply
    PO->>TG: sendMessage (vía TelegramClient)
    TG-->>Co: #12 · nombre ... Digitalizaciones (n): ...
```

## 6. Borrar un tag que está en uso

`DELETE /tags/{id}`: la regla es de dominio (`assertCanBeDeleted`), la pregunta «¿está en uso?» es del Service.

```mermaid
sequenceDiagram
    actor Ad as Administrador
    participant C as TagController [Presentación]
    participant S as TagService [Service]
    participant TR as TagRepository [Fuente de datos]
    participant T as Tag [Dominio]

    Ad->>C: DELETE /tags/1
    C->>S: delete(id)
    S->>TR: findById(id)
    alt el tag no existe
        C-->>Ad: 404 {"error": "Tag not found: 1"}
    end
    S->>TR: isInUse(id)
    TR-->>S: true
    S->>T: assertCanBeDeleted(inUse = true)
    T-->>S: TagInUseException
    C-->>Ad: 409 {"error": "The tag is in use and cannot be deleted"}
    Note over S,TR: si no está en uso: TagRepository.delete(tag) y 204
```
