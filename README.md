# Los Clauditos

Integrantes

- Nico
- Demian
- Gaby
- Lucas

# Forma de uso

```
src/main/java/ar/edu/unsam/ddso/tp/
├── TpApplication.java   # entry point
├── controller/          # Presentación: RestControllers y bot de Telegram (telegram/)
├── dto/                 # records de request/response
├── service/             # Service: casos de uso, traduce DTO ↔ dominio
├── model/               # Dominio: entidades y excepciones de reglas de negocio
├── repository/          # Fuente de datos: interfaz + JPA + en memoria
└── exception/           # 404 y GlobalExceptionHandler (400, 404, 409)
src/main/resources/      # application.properties + uno por perfil (local, prod)
src/test/java/...        # tests unitarios de entidades y Services, smoke test
docs/                    # api, arquitectura, dominio, base de datos, secuencias, test
```

## Requisito: JDK 21 en el toolchain

El `pom.xml` usa `maven-toolchains-plugin` y pide un JDK 21. Sin `~/.m2/toolchains.xml` (en Windows, `C:\Users\<usuario>\.m2\toolchains.xml`) Maven falla con «No toolchain found». Instalá un JDK 21 (por ejemplo Temurin) y creá el archivo apuntando a su carpeta:

```xml
<toolchains>
  <toolchain>
    <type>jdk</type>
    <provides><version>21</version></provides>
    <configuration><jdkHome>/ruta/al/jdk-21</jdkHome></configuration>
  </toolchain>
</toolchains>
```

## Cómo correr los tests

```bash
./mvnw test
```

## Cómo ejecutar la app en local

```bash
./mvnw spring-boot:run
```

Perfil `local` por defecto (H2 in-memory, consola en `http://localhost:8080/h2-console`).

## Bot de Telegram

El token se lee de la variable de entorno `TELEGRAM_BOT_TOKEN`. **Nunca lo subas al repo.** Sin token la app arranca igual y el bot queda apagado.

```bash
export TELEGRAM_BOT_TOKEN="pegá-acá-el-token"   # PowerShell: $env:TELEGRAM_BOT_TOKEN = "..."
./mvnw spring-boot:run                          # Windows: .\mvnw.cmd spring-boot:run
```

Comandos y cómo probarlo: [docs/test.md](docs/test.md#3-bot-de-telegram).

## Documentación

- [Arquitectura](docs/arquitectura.md): capas, actores, alcance y decisiones.
- [Dominio](docs/dominio.md): diagrama de clases y reglas.
- [Base de datos](docs/base-de-datos.md): diagrama entidad-relación.
- [Secuencias](docs/secuencias.md): diagramas de secuencia con la capa de cada clase.
- [API](docs/api.md): especificación de la API web.
- [Pruebas](docs/test.md): recorrida para probar todo el sistema.
