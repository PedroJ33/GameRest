# Redis (J-01 a J-06): estado, pruebas y riesgos

Rama: `feature/redis` (sale de `fixes`, que alinea las entidades con el modelo de documentos de Atlas).

## Qué está hecho

| Tarea | RF | Qué hace |
|---|---|---|
| J-01 | — | `RedisConnectionTest` hace PING al arrancar (como `MongoConnectionTest`). `GET /actuator/health` muestra el estado de `mongo` y `redis`. |
| J-02 | RF-36 | Rankings en vivo en conjuntos ordenados por videojuego, temporada y torneo. Se actualizan solos cuando se guarda una partida `FINALIZADA`. |
| J-03 | RF-37 | Partidas en curso en Redis (participantes, marcador parcial, tiempo transcurrido). Al finalizar se registran en MongoDB con `PartidaService.crearPartida`. |
| J-04 | RF-38 | Sesiones con expiración. El filtro JWT exige que la sesión siga en Redis; `logout` la borra. |
| J-05 | RF-39 | Cola de emparejamiento por videojuego y modo; agrupa por puntaje de habilidad parecido y crea la partida en curso. |
| J-06 | RF-40 | Caché de reportes con TTL e invalidación por colección. La usan los reportes de `/api/reportes` (J-07 a J-15). |

### Claves en Redis

| Clave | Tipo | TTL | Uso |
|---|---|---|---|
| `sesion:{jti}` | string → jugadorId | `gamerest.sesion.duracion` (24 h) | J-04 |
| `ranking:{videojuego\|temporada\|torneo}:{id}` | sorted set (jugadorId, puntos) | — | J-02 |
| `ranking:partidas_procesadas` | set | — | J-02, evita sumar dos veces una partida |
| `partida_en_curso:{id}` | string (JSON) | `gamerest.partidas-en-curso.ttl` (6 h) | J-03 |
| `partidas_en_curso` | set | — | J-03, índice de las activas |
| `jugador:{id}:partida_en_curso` | string → id de partida | igual que la partida | J-03, un jugador en una partida a la vez |
| `cola:{videojuegoId}:{modo}` | sorted set (jugadorId, puntaje de habilidad) | — | J-05 |
| `cola:jugador:{id}` | string `videojuego\|modo\|ingreso` | `gamerest.emparejamiento.espera-maxima` (30 min) | J-05 |
| `reporte:{nombre}:{parámetros}` | string (JSON) | `gamerest.reportes.cache-ttl` (10 min) | J-06 |
| `reportes:coleccion:{colección}` | set de claves de reporte | — | J-06, invalidación |
| `torneo:{id}:clasificacion` | string (JSON) | 5 min | D-06 (Dilan) |

### Endpoints

| Método y ruta | Sesión | Descripción |
|---|---|---|
| `GET /actuator/health` | no | Estado de MongoDB y Redis |
| `GET /api/jugadores/sesion` | sí | Sesión actual y segundos que le quedan |
| `POST /api/jugadores/logout` | sí | Cierra la sesión (204) |
| `GET /api/rankings/{tipo}/{id}?limite=10` | no | Top N; `tipo` = `videojuego`, `temporada` o `torneo` |
| `GET /api/rankings/{tipo}/{id}/jugadores/{jugadorId}` | no | Posición y puntos de un jugador (404 si no aparece) |
| `POST /api/rankings/{tipo}/{id}/reconstruir` | sí | Recalcula el ranking desde las partidas de MongoDB |
| `POST /api/partidas/en-curso` | sí | Inicia una partida (409 si un jugador ya está en otra) |
| `GET /api/partidas/en-curso?videojuegoId=` | no | Lista las partidas en curso |
| `GET /api/partidas/en-curso/{id}` | no | Estado, marcador y tiempo transcurrido |
| `PUT /api/partidas/en-curso/{id}/marcador` | sí | Actualiza el marcador parcial (`{"marcador": {...}}`) |
| `POST /api/partidas/en-curso/{id}/finalizar` | sí | Registra la partida en MongoDB como `FINALIZADA` |
| `DELETE /api/partidas/en-curso/{id}` | sí | Descarta la partida sin registrarla |
| `POST /api/emparejamiento/cola` | sí | El jugador de la sesión entra a la cola (`{videojuegoId, modo}`) |
| `DELETE /api/emparejamiento/cola` | sí | Sale de la cola |
| `GET /api/emparejamiento/cola?videojuegoId=&modo=` | no | Quiénes esperan, con puntaje y tiempo de espera |
| `GET /api/emparejamiento/estado` | sí | `EN_COLA`, `EMPAREJADO` (con su partida) o `LIBRE` |
| `POST /api/emparejamiento/emparejar` | sí | Forma todas las partidas posibles en una cola |

### Configuración

Variables en `.env` (ver `.env.example`): `REDIS_URL` y, opcional, `SESION_DURACION` (por ejemplo `PT30S` para probar la expiración). El resto está en `application.properties` con el prefijo `gamerest.`.

Para desarrollo local sin Upstash:

```bash
docker run -d --name gamerest-redis -p 6379:6379 redis:7-alpine
```

## Pruebas obligatorias 1 a 5

1. **Conexión con Redis:** el log de arranque muestra `GAMEREST - CONEXION CON REDIS: PONG` y `GET /actuator/health` devuelve `"redis": {"status": "UP"}`.
2. **Actualizar un ranking:** registrar una partida `FINALIZADA` y consultar `GET /api/rankings/videojuego/{id}`; el ganador suma 3 puntos. `POST .../reconstruir` devuelve los mismos puntos calculados desde MongoDB.
3. **Consultar una partida en curso:** `POST /api/partidas/en-curso`, luego `PUT .../marcador` y `GET /api/partidas/en-curso/{id}` (muestra el marcador y el tiempo transcurrido). En Redis: `GET partida_en_curso:{id}` y `TTL partida_en_curso:{id}`.
4. **Expiración de sesiones:** arrancar con `SESION_DURACION=PT10S`, iniciar sesión, consultar `GET /api/jugadores/sesion` (`expiraEnSegundos`), esperar 10 s y repetir: 401 `La sesión expiró o fue cerrada`. `POST /api/jugadores/logout` produce el mismo 401 de inmediato.
5. **Probar la caché** (ver `reportes_estado_y_pruebas.md`): pedir dos veces el mismo reporte; la primera respuesta trae `X-Cache: MISS` y la segunda `X-Cache: HIT`. Registrar una partida y volver a pedirlo: `MISS` otra vez.

Pruebas unitarias: `SesionServiceTest`, `RankingServiceTest`, `PartidaEnCursoServiceTest`, `EmparejamientoServiceTest`, `ReporteCacheTest` y casos nuevos en `JwtAuthenticationFilterTest`. También se probó de punta a punta con MongoDB y Redis locales en Docker.

## Decisiones

- **Sin tocar los servicios de otros bloques.** Los rankings y la caché reaccionan a los eventos de MongoDB (`PartidaEventosListener`, `ReporteCacheListener`), no a llamadas dentro de `PartidaService`. Lo único que cambia en código ajeno es `JwtService` (agrega el `jti`), `JwtAuthenticationFilter` (valida la sesión) y una línea en `JugadorController.iniciarSesion` (abre la sesión).
- **Partidas en curso → MongoDB.** Finalizar llama a `PartidaService.crearPartida` con estado `FINALIZADA`, así se aplican todas las validaciones de Tatiana (métricas, temporada, torneo). Si fallan, la partida sigue en curso para corregir y reintentar.
- **Puntos del ranking** 3/1/0 por victoria, empate y derrota, igual que la clasificación (RF-23).
- **Sesiones sin Redis:** se rechaza con 503 (falla cerrada). Rankings, caché y clasificación siguen funcionando desde MongoDB si Redis falla.

## Pendiente

- J-07 a J-15: en la rama `feature/reportes` (ver `reportes_estado_y_pruebas.md`).
- J-16 y J-17: integración con el frontend y gráficas (cuando exista el frontend).
- J-18: informe de pruebas integrales.

## Riesgos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| La rama sale de `fixes` (Dilan), que aún no está en `master`. | Si el PR se abre antes, incluye también el commit de `fixes`. | Unir `fixes` primero, o abrir el PR después. |
| `puntaje_habilidad` no lo actualiza nadie todavía. | La cola empareja a todos con puntaje 0 como iguales. | Cuando se actualice al cerrar partidas (RF-09/RF-15), la cola lo usa sin cambios. |
| Las escrituras con `MongoTemplate.updateFirst` (torneos) no generan eventos. | Un reporte que lee `torneos` puede quedar viejo hasta 10 min. | TTL de la caché; o invalidar explícitamente desde `TorneoService`. |
| Sumar al ranking (`SADD` + `ZINCRBY`) no es atómico. | Si Redis cae justo en medio, un ranking puede quedar incompleto. | `POST /api/rankings/{tipo}/{id}/reconstruir` lo recalcula desde MongoDB. |
| Los tokens emitidos antes de este cambio no tienen sesión en Redis. | Hay que volver a iniciar sesión una vez. | Ninguna necesaria. |
| `/actuator/health` muestra detalles (versión de Redis, bases de MongoDB). | Información interna visible sin sesión. | En producción, `management.endpoint.health.show-details=when-authorized`. |
