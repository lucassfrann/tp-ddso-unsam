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

El token se lee de una variable de entorno. **Nunca lo subas al repo** (ni en `application-*.properties` commiteados).

```bash
export TELEGRAM_BOT_TOKEN="pegá-acá-el-token"
./mvnw spring-boot:run
```

Comandos mínimos: `/buscar texto`, `/tag nombre`, y el botón «ver más» para la página siguiente. El bot usa long polling en local.

- Si `TELEGRAM_BOT_TOKEN` no está definida, la app arranca igual pero el bot queda apagado (no llama a Telegram). Así corren `./mvnw test` y el smoke test.
- En Windows (PowerShell): `$env:TELEGRAM_BOT_TOKEN = "pegá-acá-el-token"` y después `.\mvnw.cmd spring-boot:run`.
- `/buscar texto` busca por nombre; `/tag foto, familia` busca piezas con todos esos tags.
- El chat muestra los resultados de a 10. «Ver más» no guarda estado: el botón lleva la búsqueda y la página siguiente.
- Apagar la app puede tardar hasta ~35 s si hay un pedido de long polling en curso.
