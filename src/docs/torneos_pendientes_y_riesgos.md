# Torneos (D-01 a D-04 y D-07 + cancelación): pendientes y riesgos

Rama: `feature/torneos_impl`

## Qué está hecho
- Entidad `Torneo` y CRUD en `/api/torneos` (filtros `estado` y `videojuegoId`).
- Inscripción y retiro de participantes en `/api/torneos/{id}/inscritos`.
- Edición y eliminación solo en estado `INSCRIPCIONES`; videojuego y tipo no se pueden cambiar.
- D-07, ciclo de vida: `POST /{id}/iniciar` (`INSCRIPCIONES → EN_CURSO`, mínimo 16 inscritos) y `POST /{id}/finalizar` (`EN_CURSO → FINALIZADO`, registra `ganadorId`, que debe estar inscrito) y `POST /{id}/cancelar` (`INSCRIPCIONES` o `EN_CURSO` → `CANCELADO`; no aplica a torneos finalizados ni ya cancelados). Sin retroceso. Un torneo cancelado conserva su historial y no se puede editar, inscribir ni eliminar.
- Validación de jugadores inscritos (RF-21): en torneos `INDIVIDUAL` el participante debe existir en `jugadores` (400 si no). `master` con la Fase 2 de jugadores ya está integrado en la rama.
- D-04, fases y rondas (RF-22): `POST /{id}/fases` programa la siguiente fase con sus enfrentamientos y `POST /{id}/fases/{orden}/enfrentamientos/{numero}/ganador` registra el ganador de un enfrentamiento. Solo con el torneo `EN_CURSO` y solo con participantes inscritos. En `ELIMINACION_DIRECTA` cada participante juega una vez por ronda, la siguiente ronda se arma exactamente con los ganadores de la anterior y no se permite ninguna fase después de la final. En `LIGA` un participante puede repetirse en una fase y no se exigen ganadores.
- D-06, clasificación (RF-48): `GET /{id}/clasificacion` calcula la tabla desde los enfrentamientos con ganador (3 puntos por victoria; orden por puntos y menos derrotas; empates comparten posición). Incluye a todos los inscritos. La copia vive en Redis (`torneo:{id}:clasificacion`, TTL 5 min, `ClasificacionCache`): se lee de ahí, se invalida al inscribir, retirar, agregar fase, registrar ganador o eliminar, y si Redis falla se calcula desde MongoDB. La conexión se configura con la variable de entorno `REDIS_URL` (`rediss://default:<token>@host:6379`).
- 30 pruebas unitarias con mocks (`TorneoServiceTest`).
- Probado con Playwright contra un MongoDB local (no Atlas): CRUD, inscripciones con jugadores reales, transiciones, un torneo de eliminación completo (16 → 8 → 4 → 2 → 1) y concurrencia.

## Pendiente

### Depende de otras entidades (aún no existen)
| Qué falta | RF | Cuándo |
|---|---|---|
| Validar que la temporada exista y que las fechas del torneo estén dentro de su rango | RF-20 | Cuando exista `Temporada` (ver comentario en `TorneoService.validar`) |
| Validar que el equipo inscrito exista (los jugadores ya se validan) | RF-21 | Cuando exista `Equipo` |
| Validar que un id de jugador no se inscriba en un torneo de EQUIPOS y viceversa | RF-21 | Cuando exista `Equipo`; hoy en EQUIPOS se acepta cualquier id |
| Exigir que un equipo inscrito tenga su capitán o miembros válidos | RF-21 | Opcional, según criterio del equipo |

### Tareas siguientes de mi bloque
- **D-05:** asociar partidas al torneo (mismo videojuego, participantes inscritos). Hoy el ganador de cada enfrentamiento lo registra el cliente; con D-05 debería salir de la partida, y el enfrentamiento necesitará un campo `partida_id`.
- Al finalizar: actualizar "torneos ganados" del jugador o equipo y evaluar logros (RF-24). El ganador hoy lo envía el cliente; con D-06 debería calcularse desde la clasificación.

## Riesgos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| **No se ha probado contra MongoDB Atlas**, solo contra un MongoDB local. Atlas rechazaba la conexión por la lista de IPs (Network Access). | Un fallo de red o de IP en Atlas impediría usar la API aunque el código esté bien. | Autorizar la IP en Atlas y repetir una prueba rápida de los 9 endpoints. |
| El mínimo de 16 inscritos para iniciar y el ganador enviado por el cliente son decisiones de implementación, no del requerimiento. El mínimo aplica por igual a torneos de jugadores y de equipos. | 16 equipos es un número alto; puede que en torneos por equipos se quiera otro mínimo. | Confirmar; el mínimo es la constante `MIN_INSCRITOS` en `TorneoService`. |
| En torneos de EQUIPOS se pueden inscribir ids inventados mientras no exista `Equipo`. | Datos basura en `inscritos` que luego rompen la clasificación. | Cerrar el pendiente de RF-21 cuando exista `Equipo`. |
| El ganador de un enfrentamiento y el campeón del torneo los envía el cliente, y no se comprueba que el campeón sea el ganador de la final. | Un torneo de eliminación puede finalizar con un campeón distinto al de la final. | Resolverlo con D-05 y D-06 (partidas y clasificación). |
| Un torneo de eliminación no obliga a que la primera fase incluya a todos los inscritos. | Pueden quedar jugadores inscritos sin partido en la primera ronda. | Confirmar con el equipo si se necesitan byes o si debe exigirse. |
| Torneos con temporada inexistente o fechas fuera de rango. | Incumple RF-20 y puede afectar el cierre de temporada (RF-26). | Igual: validar cuando exista `Temporada`. |
| Errores con `ResponseStatusException` (404/409/400), distinto al resto del proyecto, que usa `IllegalArgumentException` y devuelve 500. | Respuestas de error inconsistentes entre módulos. | Acordar con el equipo un manejador global (`@RestControllerAdvice`) y unificar. |
| `DELETE` borra físicamente el torneo. | Se pierde el torneo sin rastro, a diferencia de videojuegos, que se desactiva. | Confirmar con el equipo si debe ser un borrado lógico. |
| Sin índices (la creación automática está desactivada por defecto). | Consultas más lentas al crecer los torneos. | Crear índices sobre `estado` y `videojuego_id` cuando haya volumen. |
| **Credenciales de Atlas en texto plano** en `application.properties`, que no está ignorado por git. | Cualquiera con acceso al repo puede entrar a la base de datos; ya están en el historial. | Moverlas a una variable de entorno y rotar la contraseña. |
| `gradlew` sin permiso de ejecución. | Falla `./gradlew` en Linux. | Usar `bash gradlew` o `chmod +x gradlew`. |
