# J-18: pruebas integrales e informe de pruebas

Fecha: 2026-12-15 · Rama: `feature/frontend` · Backend probado: `http://localhost:8081` (Atlas `gamerest_db` + Redis Upstash, datos demo de `datos_demo.md`).

## (a) Resumen

| Suite | Qué prueba | Dónde | Resultado |
|---|---|---|---|
| Unitarias (previas) | Servicios con mocks | `src/test/java/.../service`, `config`, `entity` | 148 pruebas, 0 fallos |
| **Integración web (nueva)** | Capa MVC real con `@WebMvcTest`: controladores, `ManejadorErrores` (ProblemDetail), validación `@Valid` y `JwtAuthenticationFilter`. Servicios mockeados, sin MongoDB ni Redis | `src/test/java/com/example/gamerest/integracion/` (10 clases) | **144 pruebas: 142 pasan, 2 omitidas** (`@Disabled`, documentan DEF-01 y DEF-03; fallan si se habilitan) |
| **Humo extremo a extremo (nueva)** | Flujos reales contra el backend en ejecución con datos `QA-` nuevos | `src/test/scripts/humo_api.py` | **198/208 PASS, 10 FAIL**: los 10 fallos son defectos reales (DEF-01 a DEF-10) |

`./gradlew test` completo: **292 pruebas, 0 fallos, 2 omitidas** (BUILD SUCCESSFUL).

Hallazgo más grave: **DEF-01 (crítico)**. Cualquier escritura de la API se puede hacer **sin sesión** si se codifica un carácter de la ruta (`POST /%61pi/videojuegos`). El filtro JWT compara la ruta sin decodificar y Spring MVC enruta con la ruta decodificada.

### Cómo ejecutar cada suite

```bash
# Todas las pruebas JUnit (unitarias + integración web). No necesitan MongoDB ni Redis,
# salvo GameRestApplicationTests (@SpringBootTest), que conecta a Atlas con el .env.
./gradlew test

# Solo la integración web
./gradlew test --tests 'com.example.gamerest.integracion.*'

# Humo extremo a extremo: el backend debe estar corriendo (por defecto en :8081).
# Crea datos nuevos con prefijo QA-<MMDDhhmmss>; no borra ni modifica datos existentes.
python3 src/test/scripts/humo_api.py                       # http://localhost:8081
python3 src/test/scripts/humo_api.py --base http://localhost:8080 --json resultado.json
```

El script imprime `[PASS]/[FAIL]` por verificación, un resumen por requisito y la lista de fallos, y sale con código 1 si algo falla. Tarda unos 105 s.

### Clases de integración web

| Clase | Controladores | Pruebas | Qué cubre |
|---|---|---|---|
| `FiltroJwtIntegracionTest` | todos | 56 (1 omitida) | 45 rutas de escritura sin token → 401 ProblemDetail sin llamar a ningún servicio; `Basic`, token inválido, sesión cerrada (401) y Redis caído (503); registro y login públicos; lecturas públicas; `/jugadores/sesion` y `/emparejamiento/estado` exigen sesión; el jugador del token llega al controlador; logout cierra la sesión; DEF-01 |
| `JugadorControllerIntegracionTest` | Jugador, Sesion | 16 | RF-06/07/08/10/38: 201/400 (`errores`)/409/401/403/404, JSON mal formado, sin `password` en la respuesta |
| `VideojuegoControllerIntegracionTest` | Videojuego | 11 | RF-01 a RF-05: validación anidada de métricas (`metricasPartida[0].nombre`), enum inválido, reglas del servicio → 400, 409, 404, 500 sin detalles internos |
| `PartidaControllerIntegracionTest` | Partida | 8 | RF-11/12/14: campos obligatorios, `participantes[0].jugadorId`, estado inválido, métrica inválida → 400, historial paginado, 404 |
| `PartidaEnCursoControllerIntegracionTest` | PartidaEnCurso | 12 (1 omitida) | RF-13/37: 201, `@Size`, 409 ocupado, marcador vacío, finalizar 201/400, cancelar 204, 503; DEF-03 |
| `TorneoControllerIntegracionTest` | Torneo | 15 | RF-20 a RF-24 y RF-48: validación, enum, inscripción 201/409, fases con validación anidada, ganador y partida, iniciar 409, finalizar con y sin cuerpo, clasificación |
| `TemporadaControllerIntegracionTest` | Temporada, EstadisticaTemporada | 8 | RF-25/26/27: 201, `errores`, fecha mal formada, solapamiento 400, activa 409, estado inválido, cerrar, rellenar |
| `RankingControllerIntegracionTest` | Ranking | 6 | RF-36: top, tipo sin distinguir mayúsculas, tipo inválido 400, límite, posición 404, reconstruir exige sesión, 503 |
| `ReporteControllerIntegracionTest` | Reporte, Evolucion | 7 | RF-40 a RF-47 y RF-49: `X-Cache` MISS/HIT, parámetros por defecto, fechas ISO, 400 de parámetros, vaciar caché exige sesión |
| `EquipoControllerIntegracionTest` | Equipo | 5 | RF-16 a RF-19: el capitán sale del token, `errores`, 403/409, miembros y capitanía |

`ApiWebTest` es la base común: mocks de `JwtService` y `SesionService`, `sesionActiva()`, `conToken()` y los comparadores `problema(estado)` y `camposInvalidos(campos...)`.

### Qué hace el script de humo

Registra 17 jugadores `QA-<corrida>-Jnn` (correo `qa.<corrida>.jnn@qa.gamerest.test`, clave `Qa1234!x`) y, con ellos, recorre todo esto:

- **Salud y sesión:** salud de MongoDB y Redis; registro, login y logout; sesión en Redis (401 tras logout); perfil y búsquedas.
- **Videojuegos:** CRUD de un videojuego con atributos y métricas, más un segundo videojuego con los cuatro tipos de métrica.
- **Equipos:** crear equipo, miembros, capitanía, historial y solicitud de ingreso.
- **Temporadas:** solo lectura, más validación de solapamiento (400) y de fechas invertidas.
- **Partidas y estadísticas:** partida válida y 6 casos de métrica inválida (400), estadísticas globales, logros, historial, estadísticas por temporada (RF-27), partida cancelada y estadísticas de equipo.
- **Redis:** ranking en vivo comparado con el reconstruido desde MongoDB; partida en curso (marcador, finalizar y cancelar); cola de emparejamiento hasta formar pareja; caché de reportes (MISS, HIT e invalidación).
- **Reportes:** los 9 reportes RF-41 a RF-49, comparados con lo que el propio script escribió en MongoDB.
- **Torneo:** liga individual `QA-` de 16 inscritos. Mínimo de inscritos, inicio, jornada, partida asociada sola al enfrentamiento (D-05), clasificación, ranking del torneo, campeón calculado al finalizar sin cuerpo, torneo ganado y logro de campeón.
- **Comunidad:** un logro temporal (se crea y se elimina), seguir y dejar de seguir, reseñas.

**No** cierra temporadas, **no** toca torneos ni jugadores demo (solo inicia sesión una vez con `aztecapro` para comprobar el login demo) y limpia las partidas en curso y la cola que crea.

## (b) Cobertura RF-01 a RF-49

U = unitaria (previa) · W = integración web (nueva) · H = humo real (verificaciones del script, corrida `QA-1215011357`) · RC = solo revisión de código.

| RF | Requisito | U | W | H (ok/total) | Resultado |
|---|---|---|---|---|---|
| RF-01 | Registrar videojuego | — | Videojuego | 5/5 | PASS |
| RF-02 | Atributos por género | — | Videojuego | 1/1 | PASS |
| RF-03 | Esquema de métricas | — | Videojuego | 3/3 | PASS |
| RF-04 | Consultar/actualizar/eliminar videojuego | — | Videojuego | 7/8 | FAIL menor (DEF-05) |
| RF-05 | Importar desde Steam | — | Videojuego (id no numérico) | 1/1 (solo consulta 730) | Parcial: la importación (crearía un juego sin prefijo QA) y la caché de Steam en Redis **sin cubrir** |
| RF-06 | Registrar jugador | — | Jugador | 6/6 | PASS |
| RF-07 | Autenticar jugador | JwtAuthenticationFilterTest | FiltroJwt, Jugador | 6/7 | **FAIL crítico (DEF-01)** |
| RF-08 | Consultar y actualizar perfil | — | Jugador | 3/3 | PASS |
| RF-09 | Estadísticas globales | — | — | 2/2 | PASS |
| RF-10 | Buscar y listar jugadores | — | Jugador | 5/5 | PASS |
| RF-11 | Registrar partida | — | Partida | 10/11 | FAIL menor (DEF-06: 200 en vez de 201) |
| RF-12 | Validar métricas | — | Partida | 8/8 | PASS |
| RF-13 | Estado de la partida | PartidaEnCursoServiceTest | PartidaEnCurso | 9/10 | **FAIL (DEF-04)** |
| RF-14 | Historial de partidas | — | Partida | 3/3 | PASS parcial: no hay filtros por temporada, torneo, modo ni resultado (RC) |
| RF-15 | Actualizar estadísticas al cerrar | EstadisticaTemporadaServiceTest | — | 2/2 (+ RF-19) | FAIL: no actualiza las estadísticas del equipo (DEF-02) |
| RF-16 | Crear equipo | EquipoServiceTest | Equipo | 4/4 | PASS |
| RF-17 | Administrar miembros | EquipoServiceTest | Equipo | 6/6 | PASS |
| RF-18 | Cambiar capitán | EquipoServiceTest | Equipo | 2/2 | PASS |
| RF-19 | Consultar equipo y estadísticas | EquipoServiceTest | Equipo | 1/2 | **FAIL (DEF-02)** |
| RF-20 | Crear torneo | TorneoServiceTest | Torneo | 3/3 | PASS |
| RF-21 | Inscribir participantes | TorneoServiceTest | Torneo | 5/5 | PASS |
| RF-22 | Fases y rondas (+ D-05) | TorneoServiceTest | Torneo | 3/3 | PASS |
| RF-23 | Tabla de clasificación | TorneoServiceTest | Torneo | 1/2 | FAIL (DEF-08: sin empates ni diferencia) |
| RF-24 | Ciclo de vida del torneo | TorneoServiceTest | Torneo | 5/5 | PASS |
| RF-25 | Crear y consultar temporadas | — | Temporada | 5/6 | FAIL de datos (DEF-07: dos temporadas activas) |
| RF-26 | Cerrar temporada | — | Temporada (solo ruta) | **sin cubrir** | Sin cubrir en real (no se debe cerrar la temporada activa); por RC no genera el resumen (OBS-02) |
| RF-27 | Estadísticas por temporada | EstadisticaTemporadaServiceTest | Temporada | 3/3 | PASS |
| RF-28 | Evolución del rendimiento | ReporteServiceTest | Reporte | 1/1 | PASS |
| RF-29 | Catálogo de logros | LogroServiceTest | FiltroJwt (401) | 6/6 | PASS |
| RF-30 | Otorgar logros | LogroServiceTest | — | 2/2 | PASS |
| RF-31 | Logros de un jugador | — | — | 1/1 | Parcial: se ven en el perfil con fecha; el total de puntos no se expone (RC) |
| RF-32 | Seguir jugadores | ComunidadServiceTest | FiltroJwt (401) | 6/6 | PASS |
| RF-33 | Solicitar unirse a un equipo | ComunidadServiceTest | FiltroJwt (401) | 5/5 | PASS |
| RF-34 | Publicar reseñas | ResenaServiceTest | FiltroJwt (401) | 5/5 | PASS |
| RF-35 | Consultar reseñas | ResenaServiceTest | FiltroJwt (lectura pública) | 1/1 | PASS |
| RF-36 | Rankings en vivo | RankingServiceTest | Ranking | 9/9 (incluye el ranking del torneo) | PASS |
| RF-37 | Partidas en curso | PartidaEnCursoServiceTest | PartidaEnCurso | 8/9 | FAIL (DEF-03) |
| RF-38 | Sesiones de usuario | SesionServiceTest, JwtAuthenticationFilterTest | FiltroJwt, Jugador | 5/5 | PASS (expiración por TTL de 24 h comprobada por los segundos restantes, no esperando a que venza) |
| RF-39 | Cola de emparejamiento | EmparejamientoServiceTest | FiltroJwt | 10/10 | PASS |
| RF-40 | Caché de reportes | ReporteCacheTest | Reporte | 8/9 | FAIL (DEF-10: el clasificador no se invalida) |
| RF-41 | Más victorias | ReporteServiceTest | Reporte | 2/2 | PASS (coincide con lo escrito) |
| RF-42 | Juegos populares | ReporteServiceTest | Reporte | 2/2 | PASS (coincide con lo escrito) |
| RF-43 | Rendimiento por temporada | ReporteServiceTest | Reporte | 2/2 | PASS |
| RF-44 | Mejores equipos | ReporteServiceTest | Reporte | 1/1 | PASS |
| RF-45 | Estadísticas por género | ReporteServiceTest | Reporte | 1/1 | PASS |
| RF-46 | Partidas por rango de fechas | ReporteServiceTest | Reporte | 2/3 | FAIL menor (DEF-09: incluye CANCELADA) |
| RF-47 | Evolución de un jugador | ReporteServiceTest | Reporte | 1/1 | PASS |
| RF-48 | Clasificación de un torneo | TorneoServiceTest | Torneo | 1/1 | PASS |
| RF-49 | Clasificador de jugadores | ReporteServiceTest | Reporte | 7/7 | PASS (ver DEF-10, caché desactualizada) |

Resumen: **34 RF en PASS**, **11 en FAIL** con defecto (RF-04, 07, 11, 13, 15, 19, 23, 25, 37, 40 y 46; RF-15 y RF-19 fallan por el mismo DEF-02), **3 parciales** (RF-05, 14 y 31) y **1 sin cubrir en real** (RF-26). Quedan sin prueba unitaria `VideojuegoService`, `JugadorService`, `PartidaService` y `TemporadaService`; los cubren la integración web y el humo.

## (c) Defectos encontrados

> **Correcciones aplicadas (2026-12-15):** DEF-01 (el filtro JWT ahora usa la ruta decodificada con `UrlPathHelper`), DEF-03 (`participantes` es `@NotNull` al iniciar una partida en curso) y DEF-04 (el mapa se toma de la petición o, si falta, de la partida en curso). Las dos pruebas que estaban `@Disabled` se habilitaron: la suite queda en 292 pruebas, 0 fallos, 0 saltadas. Comprobado contra el backend real: `POST /%61pi/videojuegos` sin token da 401, iniciar sin participantes da 400 y finalizar sin mapa da 201. 
>
> **Correcciones aplicadas (2026-12-15, segunda tanda):** DEF-02 (`EquipoService.registrarPartida`, una vez por equipo y partida), DEF-05 (404), DEF-06 (201), DEF-08 (empates a 1 punto, columnas `empatados` y `diferencia = ganados − perdidos`; en liga una partida empatada decide el enfrentamiento sin ganador), DEF-09 (solo `FINALIZADA`) y DEF-10 (`JugadorService` y `TorneoService` invalidan la caché de `jugadores`). DEF-07: el código ya lo impide con un índice único parcial; el dato de Atlas sigue pendiente de decidir cuál temporada se cierra. Cubierto con pruebas unitarias y web; no se volvió a correr el script de humo.


Todos se reproducen contra el backend en ejecución, salvo que se indique otra cosa. No se corrigió código de `src/main` (fuera del alcance de J-18).

### DEF-01 · Crítica · El filtro JWT se salta con rutas codificadas (RF-07) — **CORREGIDO 2026-12-15**
- **Pasos:** `curl -X POST -H 'Content-Type: application/json' -d '{}' 'http://localhost:8081/%61pi/videojuegos'`
- **Esperado:** 401. **Obtenido:** 400 «Hay campos inválidos», es decir, la petición llegó al controlador sin token. Con un cuerpo válido crearía el videojuego. Lo mismo vale para **cualquier** escritura, por ejemplo `PUT /%61pi/temporadas/{id}/cerrar`, `POST /%61pi/torneos/{id}/finalizar` o `DELETE /%61pi/reportes/cache` (no se ejecutaron para no tocar datos). Las lecturas privadas también se saltan: `GET /api/emparejamiento/%65stado` responde 200 sin sesión, y `GET '/api/jugadores/sesion;x=1'` responde 400 «CharSequence cannot be null or empty.».
- **Causa:** `JwtAuthenticationFilter` compara `request.getRequestURI()` (sin decodificar, con `;parámetros`) contra `"/api/"` y contra rutas literales, mientras Spring MVC enruta con la ruta decodificada y normalizada.
- **Sugerencia:** decidir con la ruta ya decodificada (`ServletRequestPathUtils` o `UrlPathHelper.getPathWithinApplication`), rechazar rutas con `%` o `;`, o mover la verificación a Spring Security o a un `HandlerInterceptor` (actúa sobre el handler ya resuelto).
- **Prueba:** `FiltroJwtIntegracionTest.rutaCodificadaTambienExigeToken` (`@Disabled`; falla si se habilita) y la verificación DEF-01 del script.

### DEF-02 · Alta · Las estadísticas del equipo no se actualizan al finalizar partidas (RF-15, RF-19)
- **Pasos:** crear un equipo, registrar una partida `FINALIZADA` donde un miembro juega con `equipoId` y gana, y consultar `GET /api/equipos/{id}/estadisticas`.
- **Esperado:** `partidasJugadas` y `victorias` en 1. **Obtenido:** siguen en 0. `PartidaService` solo actualiza jugadores; del equipo solo se toca `torneosGanados` (al finalizar un torneo).
- **Efecto:** el reporte RF-44, que se calcula desde las partidas, muestra 1 partida y 1 victoria para el mismo equipo. Las dos fuentes se contradicen.

### DEF-03 · Media · Iniciar una partida en curso sin `participantes` da 500 (RF-37) — **CORREGIDO 2026-12-15**
- **Pasos:** `POST /api/partidas/en-curso` con token y cuerpo `{"videojuegoId":"<id>","modo":"Duelo"}`.
- **Esperado:** 400 con `errores.participantes`. **Obtenido:** 500 «Error interno del servidor».
- **Causa:** `PartidaEnCursoRequest.participantes` tiene `@Size(min = 2)` pero no `@NotNull` (`@Size` acepta null), y el servicio recorre la lista nula.
- **Prueba:** `PartidaEnCursoControllerIntegracionTest.iniciarSinParticipantesDevuelve400` (`@Disabled`).

### DEF-04 · Alta · Finalizar una partida en curso sin `mapa` da 500 (RF-13, RF-37, RF-39) — **CORREGIDO 2026-12-15**
- **Pasos:** iniciar una partida en curso sin `mapa` (o dejar que la cree el emparejamiento) y finalizarla sin `mapa`.
- **Esperado:** 201. **Obtenido:** 500. Con `"mapa":"X"` responde 201 (comprobado).
- **Causa:** `PartidaEnCursoService.finalizar` usa `Objects.requireNonNullElse(request.mapa(), partida.mapa())`, que lanza NPE cuando ambos son nulos.
- **Efecto:** **ninguna partida creada por la cola de emparejamiento** (siempre sin mapa) se puede finalizar si el cliente no envía `mapa`; queda en Redis hasta el TTL de 6 h. La prueba unitaria no lo detecta porque inicia con `"Mapa"`.
- **Sugerencia:** `request.mapa() != null ? request.mapa() : partida.mapa()`.

### DEF-05 · Baja · Consultar un videojuego desactivado responde 400 (RF-04)
- `DELETE /api/videojuegos/{id}` y luego `GET /api/videojuegos/{id}` → 400 «El videojuego está desactivado». Lo esperable es 404 (o 200 con `activo:false`). Lo mismo pasa con `PUT` y con un segundo `DELETE`.

### DEF-06 · Baja · `POST /api/partidas` responde 200 en vez de 201 (RF-11)
- Es la única alta de la API que no devuelve 201 Created (`PartidaController.crearPartida` no usa `@ResponseStatus` ni `ResponseEntity.status(CREATED)`).

### DEF-07 · Media · Hay dos temporadas ACTIVA a la vez en Atlas (RF-25)
- `GET /api/temporadas/estado/ACTIVA` devuelve «Temporada 2026 - S2» y «Temporada 2027». El servicio impide crear una segunda activa (409), así que el dato entró por fuera de la API o por una carrera.
- **Efectos:** `PartidaService.validarTemporada` sin `temporadaId` toma la que contiene la fecha (hoy funciona porque no se solapan), y la regla de RF-25 no se cumple en los datos.
- **Sugerencia:** decidir cuál queda activa. No hay índice único ni control de concurrencia en la creación.

### DEF-08 · Media · La clasificación del torneo no tiene empates ni diferencia (RF-23)
- `GET /api/torneos/{id}/clasificacion` devuelve `posicion, participanteId, jugados, ganados, perdidos, puntos`. RF-23 pide además empates, la diferencia (como desempate) y 1 punto por empate. Hoy un empate no puntúa.

### DEF-09 · Baja · RF-46 incluye partidas CANCELADA
- `GET /api/reportes/partidas?desde=<hoy>&hasta=<hoy>&videojuego=<id>` cuenta y lista también partidas `CANCELADA` (y `EN_CURSO`). El resto de reportes y el comentario de `ReporteService` («solo FINALIZADA») las excluyen, y RF-46 habla de «partidas jugadas».

### DEF-10 · Media · La caché del clasificador de jugadores no se invalida al registrar partidas (RF-40, RF-49)
- **Pasos:** consultar `GET /api/reportes/clasificador-jugadores?criterio=pais` dos veces (HIT), registrar una partida entre dos jugadores de Colombia y volver a consultar.
- **Obtenido:** HIT con el mismo `promedioPartidas` (comprobado: 4.75 antes y después).
- **Causa:** el reporte depende solo de la colección `jugadores`, y las estadísticas del jugador se actualizan con `updateOne` o `updateMulti`, que no emiten `AfterSaveEvent` y por tanto no invalidan nada. Queda desactualizado hasta el TTL (10 min). Lo mismo puede ocurrir con `torneosGanados` en RF-44, que se actualiza con `updateFirst` (por revisión de código).
- **Sugerencia:** invalidar `jugadores` desde `JugadorService.actualizarEstadisticasPartida` y `TorneoService.registrarTorneoGanado`, o hacer que el clasificador dependa también de `partidas`.

### Observaciones por revisión de código (no reproducidas contra Atlas)
- **OBS-01 · Media:** `ManejadorErrores` devuelve el mensaje de **cualquier** `IllegalArgumentException`, incluidas las de librerías (ver «CharSequence cannot be null or empty.» en DEF-01). Conviene usar una excepción propia para las reglas de negocio.
- **OBS-02 · Media (RF-26):** `TemporadaService.cerrarTemporada` solo cambia el estado a `FINALIZADA`; no genera el resumen por jugador y equipo que pide RF-26 (depende de lo acumulado en `estadisticas_temporada`, RF-27). Además, `TorneoService.validar` no rechaza crear torneos en una temporada cerrada (RF-26: «no admite nuevas partidas ni torneos»; las partidas sí se rechazan).
- **OBS-03 · Baja:** el JSON de error de `JwtAuthenticationFilter` se arma concatenando texto sin escapar (hoy los mensajes son fijos).

## (d) Riesgos pendientes

| Riesgo | Impacto | Recomendación |
|---|---|---|
| **No hay autorización, solo autenticación.** Cualquier jugador con sesión puede cerrar temporadas, finalizar o cancelar torneos ajenos, editar o desactivar videojuegos, registrar partidas a nombre de otros jugadores y vaciar la caché de reportes | Datos manipulables por cualquier usuario registrado (agravado por DEF-01: ni siquiera hace falta registrarse) | Roles (administrador/organizador) o reglas de propiedad; como mínimo, que quien registra una partida participe en ella |
| RF-26 (cerrar temporada) no se probó contra datos reales | Lo único que se sabe del cierre real es lo que muestra la revisión de código (OBS-02) | Probarlo en una base de pruebas (no en Atlas demo) con una temporada propia |
| `GameRestApplicationTests` (`@SpringBootTest`) conecta a Atlas y Redis reales | `./gradlew test` falla sin red o sin `.env` | Perfil de pruebas con contenedores o excluirlo de la suite por defecto |
| La expiración natural de la sesión (TTL 24 h) no se esperó | Solo se verificó el TTL restante y el cierre por logout | Prueba con `SESION_DURACION=PT10S` en un entorno de pruebas |
| Cada corrida del script de humo agrega datos `QA-` permanentes (17 jugadores, 2 videojuegos, 1 equipo, ~7 partidas, 1 torneo finalizado, 2 reseñas) que entran en los reportes, los rankings de temporada y el clasificador | Los reportes demo cambian un poco tras cada corrida | Correrlo contra una base de pruebas, o borrar luego los documentos con alias `QA-` o correo `@qa.gamerest.test` |
| Steam (RF-05) es un servicio externo | La prueba de humo falla si no hay red | Tratar el fallo de Steam aparte del resto |
| Concurrencia (dos inscripciones o emparejamientos simultáneos) solo cubierta por pruebas unitarias con mocks | Carreras no observadas con Redis/Mongo reales | Prueba de carga ligera en un entorno de pruebas |

### Datos QA creados durante este trabajo (Atlas)
Corridas `QA-1215010454`, `QA-1215010752`, `QA-1215011018` y `QA-1215011357` (más una partida manual en `QA-1215011018` para confirmar DEF-10). Todo lleva alias `QA-<corrida>-…`, títulos `QA-<corrida> …` y correos `@qa.gamerest.test`. La primera corrida dejó una partida en curso sin poder cerrarse por DEF-04; se finalizó a mano con `mapa`. No quedan partidas en curso ni jugadores en cola de estas corridas. No se modificó ni borró ningún dato demo.

## Anexo: salida de la última corrida del script (`QA-1215011357`)

<details>
<summary>198/208 PASS, 10 FAIL (clic para ver la salida completa)</summary>

```
GameRest - pruebas de humo J-18 contra http://localhost:8081 (corrida QA-1215011357)
== Salud (MongoDB y Redis)
  [PASS] J-01   health UP
  [PASS] J-01   MongoDB conectado
  [PASS] J-01   Redis conectado
== Jugadores, login, logout y sesión
  [PASS] RF-06  registrar 17 jugadores QA (201)
  [PASS] RF-06  la respuesta no expone la contraseña ni su hash
  [PASS] RF-06  estadísticas iniciales en cero y fecha de registro asignada
  [PASS] RF-06  correo repetido -> 409
  [PASS] RF-06  alias repetido -> 409
  [PASS] RF-06  campos inválidos -> 400 con 'errores' por campo
  [PASS] RF-07  login correcto devuelve token Bearer
  [PASS] RF-07  contraseña incorrecta -> 401
  [PASS] RF-07  login de la cuenta demo aztecapro
  [PASS] RF-38  GET /sesion con token: jugador y segundos restantes (0, 24h]
  [PASS] RF-38  GET /sesion sin token -> 401
  [PASS] RF-38  sesión del J16 activa antes del logout
  [PASS] RF-07  logout -> 204
  [PASS] RF-38  tras logout GET /sesion -> 401
  [PASS] RF-38  tras logout una escritura -> 401
  [PASS] RF-07  escritura sin token -> 401 ProblemDetail
  [PASS] RF-07  token inválido -> 401
  [FAIL] RF-07  DEF-01 ruta codificada /%61pi/videojuegos sin token -> 401  -> HTTP 400 {"detail":"Hay campos inválidos","status":400,"title":"Bad Request","errores":{"titulo":"El título es obligatorio","genero":"El género es obli
  [PASS] RF-08  actualizar el propio perfil
  [PASS] RF-08  modificar el perfil de otro jugador -> 403
  [PASS] RF-08  consultar perfil
  [PASS] RF-10  buscar por alias encuentra los 17 jugadores QA
  [PASS] RF-10  filtrar por país
  [PASS] RF-10  filtrar por plataforma
  [PASS] RF-10  GET /api/jugadores/genero/Deportes
  [PASS] RF-10  GET /api/jugadores/nivel/1
== Videojuegos
  [PASS] RF-01  registrar videojuego -> 201
  [PASS] RF-02  atributos específicos por género guardados
  [PASS] RF-03  esquema de métricas guardado (nombre, tipo, obligatoria)
  [PASS] RF-01  título repetido -> 409
  [PASS] RF-01  género no soportado -> 400
  [PASS] RF-01  sin plataformas ni modos -> 400 con errores
  [PASS] RF-03  métrica con nombre repetido -> 400
  [PASS] RF-03  métrica sin tipo -> 400
  [PASS] RF-04  consultar detalle
  [PASS] RF-04  actualizar videojuego
  [PASS] RF-04  filtro genero incluye el juego QA
  [PASS] RF-04  filtro plataforma incluye el juego QA
  [PASS] RF-04  filtro desarrolladora incluye el juego QA
  [PASS] RF-04  eliminar (desactivar) -> 204
  [PASS] RF-04  el juego desactivado ya no se lista
  [FAIL] RF-04  DEF-05 consultar un juego desactivado -> 404  -> HTTP 400 {"detail":"El videojuego está desactivado","status":400,"title":"Bad Request"}
  [PASS] RF-05  consultar un juego en la API de Steam (appid 730)
  [PASS] RF-01  registrar el videojuego de partidas (4 tipos de métrica)
== Equipos y solicitudes
  [PASS] RF-16  crear equipo con otro jugador como capitán -> 403
  [PASS] RF-16  crear equipo -> 201, creador capitán y primer miembro
  [PASS] RF-16  fecha de creación asignada
  [PASS] RF-16  nombre de equipo repetido -> 409
  [PASS] RF-17  el capitán agrega un miembro
  [PASS] RF-17  agregar dos veces al mismo jugador -> 400
  [PASS] RF-17  un no capitán no agrega miembros -> 403
  [PASS] RF-17  un miembro no puede crear/estar en otro equipo -> 400
  [PASS] RF-18  transferir la capitanía a un miembro
  [PASS] RF-18  nuevo capitán que no es miembro -> 400
  [PASS] RF-17  el nuevo capitán retira al anterior
  [PASS] RF-17  el retirado queda en el historial con fecha de salida
  [PASS] RF-19  miembros activos = 1
  [PASS] RF-33  solicitar unirse a un equipo -> 201
  [PASS] RF-33  segunda solicitud pendiente -> rechazada (4xx)
  [PASS] RF-33  listar solicitudes pendientes
  [PASS] RF-33  el capitán acepta la solicitud
  [PASS] RF-33  el aceptado pasa a ser miembro
== Temporadas (solo lectura + validaciones)
  [PASS] RF-25  consultar temporadas y hallar la activa de hoy
  [FAIL] RF-25  DEF-07 solo hay una temporada ACTIVA a la vez (datos de Atlas)  -> ['Temporada 2026 - S2', 'Temporada 2027']
  [PASS] RF-25  consultar temporada por id
  [PASS] RF-25  temporada con fechas solapadas -> 400
  [PASS] RF-25  fecha de inicio posterior al fin -> 400
  [PASS] RF-25  temporada sin campos -> 400 con errores
== Partidas, métricas y estadísticas
  [PASS] RF-11  registrar partida válida (2xx)
  [FAIL] RF-11  DEF-06 registrar partida responde 201 Created  -> 200
  [PASS] RF-11  temporada asignada sola según la fecha
  [PASS] RF-12  métricas guardadas con su tipo
  [PASS] RF-12  métrica no definida en el esquema -> 400 indicando la métrica
  [PASS] RF-12  falta métrica obligatoria -> 400 indicando la métrica
  [PASS] RF-12  tipo NUMERO con texto -> 400 indicando la métrica
  [PASS] RF-12  PORCENTAJE fuera de 0-100 -> 400 indicando la métrica
  [PASS] RF-12  TIEMPO sin formato HH:mm:ss -> 400 indicando la métrica
  [PASS] RF-12  TEXTO con número -> 400 indicando la métrica
  [PASS] RF-11  modo que no es del videojuego -> 400
  [PASS] RF-11  jugador inexistente -> 400
  [PASS] RF-11  jugador repetido en la partida -> 400
  [PASS] RF-11  partida sin campos -> 400 con errores
  [PASS] RF-12  las partidas inválidas no se registraron
  [PASS] RF-09  ganador: 1 partida, 1 victoria, +10 de habilidad, 0.2 h
  [PASS] RF-09  perdedor: 1 derrota y habilidad mínima 0
  [PASS] RF-30  logro 'Primera sangre' otorgado al jugar la primera partida
  [PASS] RF-31  los logros del jugador se consultan con su fecha (perfil)
  [PASS] RF-14  historial del jugador paginado
  [PASS] RF-14  historial del videojuego
  [PASS] RF-14  página negativa -> 400
  [PASS] RF-27  fila de estadísticas por temporada creada (1 partida, 1 victoria)
  [PASS] RF-27  métricas promedio acumuladas (goles=3)
  [PASS] RF-27  consultar estadísticas de la temporada
  [PASS] RF-13  registrar partida CANCELADA
  [PASS] RF-13  la partida cancelada no suma estadísticas
  [PASS] RF-11  partida con equipo del participante
  [FAIL] RF-19  DEF-02 las estadísticas del equipo suman la partida ganada  -> antes={'partidasJugadas': 0, 'victorias': 0, 'derrotas': 0, 'torneosGanados': 0} después={'partidasJugadas': 0, 'victorias': 0, 'derrotas': 0, 'torneos
  [PASS] RF-11  jugador que no es miembro del equipo indicado -> 400
== Rankings en vivo
  [PASS] RF-36  ranking en vivo del videojuego: 3 puntos por victoria, 0 por derrota
  [PASS] RF-36  la partida CANCELADA no entra al ranking
  [PASS] RF-36  posición de un jugador
  [PASS] RF-36  jugador fuera del ranking -> 404
  [PASS] RF-36  ranking por temporada incluye la partida
  [PASS] RF-36  reconstruir sin token -> 401
  [PASS] RF-36  ranking en vivo (Redis) == reconstruido desde MongoDB
  [PASS] RF-36  tipo de ranking inválido -> 400
== Partidas en curso
  [PASS] RF-37  iniciar partida en curso -> 201
  [PASS] RF-37  consultar partida en curso (participantes y tiempo)
  [PASS] RF-37  actualizar marcador parcial
  [PASS] RF-37  listar partidas en curso del videojuego
  [PASS] RF-37  un jugador no puede estar en dos partidas en curso -> 409
  [FAIL] RF-37  DEF-03 iniciar sin participantes -> 400 (validación)  -> HTTP 500 {"detail":"Error interno del servidor","status":500,"title":"Internal Server Error"}
  [PASS] RF-37  un solo participante -> 400
  [PASS] RF-13  finalizar con métricas inválidas -> 400
  [PASS] RF-13  tras el fallo la partida sigue en curso
  [PASS] RF-13  finalizar -> 201 y queda FINALIZADA en MongoDB
  [PASS] RF-13  al finalizar sale de Redis (404)
  [PASS] RF-13  la partida finalizada aparece en el historial
  [PASS] RF-15  al finalizar se actualizan las estadísticas del jugador
  [PASS] RF-15  al finalizar se actualiza el ranking en vivo
  [PASS] RF-37  iniciar partida en curso sin mapa
  [FAIL] RF-13  DEF-04 finalizar una partida en curso sin mapa -> 201  -> HTTP 500 {"detail":"Error interno del servidor","status":500,"title":"Internal Server Error"}
  [PASS] RF-37  iniciar otra partida en curso
  [PASS] RF-13  cancelar partida en curso -> 204
  [PASS] RF-13  la cancelada no se registra
== Cola de emparejamiento
  [PASS] RF-39  GET /emparejamiento/estado sin token -> 401
  [PASS] RF-39  entrar a la cola -> EN_COLA
  [PASS] RF-39  estado del jugador en cola
  [PASS] RF-39  entrar dos veces -> 409
  [PASS] RF-39  listar la cola
  [PASS] RF-39  salir de la cola -> 204
  [PASS] RF-39  salir sin estar en cola -> 404
  [PASS] RF-39  modo que no es del videojuego -> 400
  [PASS] RF-39  dos jugadores con habilidad similar quedan EMPAREJADOS
  [PASS] RF-39  el otro jugador ve su partida
== Caché de reportes
  [PASS] RF-40  primera consulta X-Cache: MISS
  [PASS] RF-40  segunda consulta X-Cache: HIT con el mismo resultado
  [PASS] RF-40  registrar una partida nueva
  [PASS] RF-40  la partida invalida la caché (MISS) y el reporte refleja la victoria
  [PASS] RF-40  registrar una partida de dos jugadores de Colombia
  [FAIL] RF-40  DEF-10 la partida invalida el clasificador de jugadores (RF-49)  -> antes=('HIT', 71, 4.75) después=('HIT', 71, 4.75)
  [PASS] RF-40  vaciar la caché sin token -> 401
  [PASS] RF-40  vaciar la caché con token
  [PASS] RF-40  tras vaciar, la consulta vuelve a MISS
== Reportes RF-41 a RF-49
     (el script registró 5 partidas finalizadas con 8 jugadores distintos)
  [PASS] RF-41  top victorias: J02 con 2 victorias en 2 partidas (100 %)
  [PASS] RF-41  top victorias por temporada
  [PASS] RF-42  juegos populares: el juego QA con 5 partidas y 8 jugadores únicos
  [PASS] RF-42  horas jugadas acumuladas (> 0)
  [PASS] RF-43  rendimiento por temporada (jugadores) del juego QA
  [PASS] RF-43  rendimiento por temporada (equipos)
  [PASS] RF-44  mejores equipos: el equipo QA con 1 partida y 1 victoria
  [PASS] RF-45  estadísticas por género incluyen DEPORTES
  [PASS] RF-46  partidas del rango en orden cronológico
  [FAIL] RF-46  DEF-09 solo cuenta partidas jugadas (FINALIZADA): 5  -> total=6 estados=['FINALIZADA', 'CANCELADA', 'FINALIZADA', 'FINALIZADA', 'FINALIZADA', 'FINALIZADA']
  [PASS] RF-46  desde posterior a hasta -> 400
  [PASS] RF-47  evolución del jugador por temporada (2 victorias)
  [PASS] RF-28  la evolución incluye habilidad y métricas promedio
  [PASS] RF-49  clasificador por pais
  [PASS] RF-49  clasificador por plataforma
  [PASS] RF-49  clasificador por genero
  [PASS] RF-49  clasificador por nivel
  [PASS] RF-49  clasificador por habilidad
  [PASS] RF-49  el grupo Perú incluye al jugador QA actualizado
  [PASS] RF-49  criterio inválido -> 400
== Torneo QA (liga individual de 16)
  [PASS] RF-20  fechas fuera de la temporada -> 400
  [PASS] RF-20  videojuego inexistente -> 400
  [PASS] RF-20  crear torneo -> 201 en INSCRIPCIONES
  [PASS] RF-21  inscribir 15 jugadores
  [PASS] RF-24  iniciar con 15 inscritos (mínimo 16) -> 409
  [PASS] RF-21  inscribir al 16.º
  [PASS] RF-21  inscripción duplicada -> 409
  [PASS] RF-21  un equipo en torneo individual -> 400
  [PASS] RF-24  iniciar con 16 -> EN_CURSO
  [PASS] RF-21  inscribir con el torneo iniciado -> 409
  [PASS] RF-22  enfrentamiento con un no inscrito -> 4xx
  [PASS] RF-22  programar la jornada 1 -> 201
  [PASS] RF-11  partida de torneo con un jugador no inscrito -> 400
  [PASS] RF-11  partida del torneo (J12 gana a J13)
  [PASS] RF-22  D-05 la partida se asocia sola al enfrentamiento (ganador y partidaId)
  [PASS] RF-23  clasificación recalculada: J12 1.º con 3 puntos, J13 con 1 derrota
  [PASS] RF-48  la clasificación incluye a los 16 inscritos
  [FAIL] RF-23  DEF-08 la tabla incluye empates y diferencia  -> ['posicion', 'participanteId', 'jugados', 'ganados', 'perdidos', 'puntos']
  [PASS] RF-36  ranking en vivo del torneo
  [PASS] RF-24  finalizar sin cuerpo calcula el campeón (líder único J12)
  [PASS] RF-24  finalizar dos veces -> 409
  [PASS] RF-24  al campeón se le suma un torneo ganado
  [PASS] RF-30  logro 'Campeón de torneo' otorgado al finalizar
== Logros, comunidad y reseñas
  [PASS] RF-29  logro con puntos 0 -> 400
  [PASS] RF-29  crear logro -> 201
  [PASS] RF-29  consultar logro
  [PASS] RF-29  actualizar logro
  [PASS] RF-29  eliminar logro -> 204
  [PASS] RF-29  logro eliminado -> 404
  [PASS] RF-32  seguir a otro jugador -> 204
  [PASS] RF-32  seguir dos veces -> 4xx
  [PASS] RF-32  seguirse a sí mismo -> 400
  [PASS] RF-32  consultar a quién sigue
  [PASS] RF-32  consultar seguidores
  [PASS] RF-32  dejar de seguir -> 204
  [PASS] RF-34  calificación 6 -> 400
  [PASS] RF-34  publicar reseña -> 201
  [PASS] RF-34  segunda reseña del mismo jugador -> 409
  [PASS] RF-34  editar la reseña de otro -> 403
  [PASS] RF-34  otro jugador publica su reseña
  [PASS] RF-35  reseñas con promedio 4.0, ordenadas por calificación
== Resumen por requisito
  J-01   PASS  (3 ok, 0 fallos)
  RF-01  PASS  (5 ok, 0 fallos)
  RF-02  PASS  (1 ok, 0 fallos)
  RF-03  PASS  (3 ok, 0 fallos)
  RF-04  FAIL  (7 ok, 1 fallos)
  RF-05  PASS  (1 ok, 0 fallos)
  RF-06  PASS  (6 ok, 0 fallos)
  RF-07  FAIL  (6 ok, 1 fallos)
  RF-08  PASS  (3 ok, 0 fallos)
  RF-09  PASS  (2 ok, 0 fallos)
  RF-10  PASS  (5 ok, 0 fallos)
  RF-11  FAIL  (10 ok, 1 fallos)
  RF-12  PASS  (8 ok, 0 fallos)
  RF-13  FAIL  (9 ok, 1 fallos)
  RF-14  PASS  (3 ok, 0 fallos)
  RF-15  PASS  (2 ok, 0 fallos)
  RF-16  PASS  (4 ok, 0 fallos)
  RF-17  PASS  (6 ok, 0 fallos)
  RF-18  PASS  (2 ok, 0 fallos)
  RF-19  FAIL  (1 ok, 1 fallos)
  RF-20  PASS  (3 ok, 0 fallos)
  RF-21  PASS  (5 ok, 0 fallos)
  RF-22  PASS  (3 ok, 0 fallos)
  RF-23  FAIL  (1 ok, 1 fallos)
  RF-24  PASS  (5 ok, 0 fallos)
  RF-25  FAIL  (5 ok, 1 fallos)
  RF-27  PASS  (3 ok, 0 fallos)
  RF-28  PASS  (1 ok, 0 fallos)
  RF-29  PASS  (6 ok, 0 fallos)
  RF-30  PASS  (2 ok, 0 fallos)
  RF-31  PASS  (1 ok, 0 fallos)
  RF-32  PASS  (6 ok, 0 fallos)
  RF-33  PASS  (5 ok, 0 fallos)
  RF-34  PASS  (5 ok, 0 fallos)
  RF-35  PASS  (1 ok, 0 fallos)
  RF-36  PASS  (9 ok, 0 fallos)
  RF-37  FAIL  (8 ok, 1 fallos)
  RF-38  PASS  (5 ok, 0 fallos)
  RF-39  PASS  (10 ok, 0 fallos)
  RF-40  FAIL  (8 ok, 1 fallos)
  RF-41  PASS  (2 ok, 0 fallos)
  RF-42  PASS  (2 ok, 0 fallos)
  RF-43  PASS  (2 ok, 0 fallos)
  RF-44  PASS  (1 ok, 0 fallos)
  RF-45  PASS  (1 ok, 0 fallos)
  RF-46  FAIL  (2 ok, 1 fallos)
  RF-47  PASS  (1 ok, 0 fallos)
  RF-48  PASS  (1 ok, 0 fallos)
  RF-49  PASS  (7 ok, 0 fallos)
TOTAL: 198/208 PASS, 10 FAIL  (106.9 s)  corrida QA-1215011357
Fallos:
  - RF-07 DEF-01 ruta codificada /%61pi/videojuegos sin token -> 401: HTTP 400 {"detail":"Hay campos inválidos","status":400,"title":"Bad Request","errores":{"titulo":"El título es obligatorio","genero":"El género es obligatorio",
  - RF-04 DEF-05 consultar un juego desactivado -> 404: HTTP 400 {"detail":"El videojuego está desactivado","status":400,"title":"Bad Request"}
  - RF-25 DEF-07 solo hay una temporada ACTIVA a la vez (datos de Atlas): ['Temporada 2026 - S2', 'Temporada 2027']
  - RF-11 DEF-06 registrar partida responde 201 Created: 200
  - RF-19 DEF-02 las estadísticas del equipo suman la partida ganada: antes={'partidasJugadas': 0, 'victorias': 0, 'derrotas': 0, 'torneosGanados': 0} después={'partidasJugadas': 0, 'victorias': 0, 'derrotas': 0, 'torneosGanados':
  - RF-37 DEF-03 iniciar sin participantes -> 400 (validación): HTTP 500 {"detail":"Error interno del servidor","status":500,"title":"Internal Server Error"}
  - RF-13 DEF-04 finalizar una partida en curso sin mapa -> 201: HTTP 500 {"detail":"Error interno del servidor","status":500,"title":"Internal Server Error"}
  - RF-40 DEF-10 la partida invalida el clasificador de jugadores (RF-49): antes=('HIT', 71, 4.75) después=('HIT', 71, 4.75)
  - RF-46 DEF-09 solo cuenta partidas jugadas (FINALIZADA): 5: total=6 estados=['FINALIZADA', 'CANCELADA', 'FINALIZADA', 'FINALIZADA', 'FINALIZADA', 'FINALIZADA']
  - RF-23 DEF-08 la tabla incluye empates y diferencia: ['posicion', 'participanteId', 'jugados', 'ganados', 'perdidos', 'puntos']
```
</details>
