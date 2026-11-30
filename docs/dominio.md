# Modelo de dominio

Clases de la capa **Dominio** (`ar.edu.unsam.ddso.tp.model`). Las reglas viven en las entidades, no en el Service: **el Service pregunta, la entidad decide**. Si hace falta un dato de la base (¿el tag está en uso?, ¿el nombre ya existe?), el Service se lo pregunta al Repository y se lo pasa a la entidad.

```mermaid
classDiagram
    class Piece {
        Long id
        String name
        LocalDate loadDate
        String description
        +create(name, description)$ Piece
        +addDigitalization(url, description) Digitalization
    }
    class Digitalization {
        Long id
        String url
        String description
        Piece piece
        Set~Tag~ tags
        +create(piece, url, description)$ Digitalization
        +tagWith(tag)
        +untag(tag)
        +getTags() Set~Tag~ solo lectura
    }
    class Tag {
        Long id
        String name
        +normalizeName(name)$ String
        +create(name, nameTaken)$ Tag
        +rename(name, nameTaken)
        +assertCanBeDeleted(inUse)
    }
    class PieceSearchCriteria {
        <<record>>
        String name
        String description
        LocalDate from
        LocalDate to
        Set~String~ tagNames
        int page
        int size
        MAX_PAGE_SIZE = 50
    }
    class DomainException {
        <<RuntimeException>>
    }
    Piece "1" *-- "*" Digitalization : tiene
    Digitalization "*" --> "*" Tag : catalogada con
    DomainException <|-- PieceNameRequiredException
    DomainException <|-- InvalidDigitalizationUrlException
    DomainException <|-- DigitalizationDescriptionRequiredException
    DomainException <|-- TagNameRequiredException
    DomainException <|-- TagNameAlreadyExistsException
    DomainException <|-- TagInUseException
    DomainException <|-- InvalidSearchDateRangeException
    DomainException <|-- InvalidSearchPageException
    DomainException <|-- TextTooLongException
```

`$` marca un método estático. Las flechas son las asociaciones JPA: `Piece` es dueña de sus digitalizaciones (`cascade = ALL`, `orphanRemoval`); `Digitalization` conoce a su `Piece` y a sus `Tag`; `Tag` no conoce a nadie (relación unidireccional).

## Reglas que cumple cada entidad

| Entidad | Método | Regla | Si se rompe |
|---|---|---|---|
| `Piece` | `create` | El nombre es obligatorio. Nombre y descripción (opcional) tienen hasta 255 caracteres. La fecha de carga (`loadDate`) la asigna el sistema (hoy), no el cliente. | `PieceNameRequiredException`, `TextTooLongException` |
| `Piece` | `addDigitalization` | Crea la digitalización y la agrega a la pieza. | (ver `Digitalization.create`) |
| `Digitalization` | `create` | La URL es `http` o `https`, se guarda sin espacios y tiene hasta 2048 caracteres (sin contar esos espacios); la descripción es obligatoria y tiene hasta 255. | `InvalidDigitalizationUrlException`, `DigitalizationDescriptionRequiredException`, `TextTooLongException` |
| `Digitalization` | `tagWith` | No acepta `null` ni repite un tag que ya tiene. `getTags()` devuelve una vista de solo lectura: la única forma de agregar un tag es `tagWith`. | no falla: asignar dos veces el mismo tag es idempotente |
| `Digitalization` | `untag` | Saca el tag con el mismo criterio que `tagWith` (mismo objeto o mismo id). No acepta `null`. | no falla: sacar un tag que no tiene no cambia nada |
| `Tag` | `create` / `rename` | El nombre (sin espacios al borde) es obligatorio y tiene hasta 255 caracteres. La entidad lo rechaza si el Service le dice que ya existe (`nameTaken`). La comparación sin distinguir mayúsculas la hace el Repository (`existsByNameIgnoreCase` al crear, `existsByNameIgnoreCaseAndIdNot` al renombrar) y el Service se la pasa: el Service pregunta, la entidad decide. | `TagNameRequiredException`, `TextTooLongException`, `TagNameAlreadyExistsException` |
| `Tag` | `assertCanBeDeleted` | Un tag en uso por alguna digitalización no se borra. | `TagInUseException` |
| `PieceSearchCriteria` | constructor | `from` no puede ser posterior a `to`; `page >= 0` y `1 <= size <= 50`. Normaliza texto y tags a minúsculas. | `InvalidSearchDateRangeException`, `InvalidSearchPageException` |

Las excepciones de dominio se traducen en la capa de Presentación: `DomainException` → **400**; `TagInUseException` y `TagNameAlreadyExistsException` → **409**. «Pieza, digitalización o tag inexistente» **no** es regla de dominio: es orquestación del Service y responde **404** (`ResourceNotFoundException`).

`PieceSearchCriteria` es lo que pide un consultante al buscar. La usan la API REST y el bot de Telegram, así que las dos entradas validan igual.
