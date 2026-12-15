# Torneos (D-01 a D-04 y D-07 + cancelación): pendientes y riesgos

Rama: `feature/torneos_impl`

## Qué está hecho
- Entidad `Torneo` y CRUD en `/api/torneos` (filtros `estado` y `videojuegoId`).
- Inscripción y retiro de participantes en `/api/torneos/{id}/inscritos`.
- Edición y eliminación solo en estado `INSCRIPCIONES`; videojuego y tipo no se pueden cambiar.
- D-07, ciclo de vida: `POST /{id}/iniciar` (`INSCRIPCIONES → EN_CURSO`, mínimo 16 inscritos en torneos de jugadores y 8 en torneos de equipos; en eliminación directa la cantidad debe ser potencia de 2, sin byes) y `POST /{id}/finalizar` (`EN_CURSO → FINALIZADO`, registra `ganadorId`, que debe estar inscrito y ser el campeón real: en eliminación directa el ganador de la final, que ya debe estar jugada; en liga, quien encabeza la clasificación) y `POST /{id}/cancelar` (`INSCRIPCIONES` o `EN_CURSO` → `CANCELADO`; no aplica a torneos finalizados ni ya cancelados). Sin retroceso. Un torneo cancelado conserva su historial y no se puede editar, inscribir ni eliminar.
- Validación de jugadores inscritos (RF-21): en torneos `INDIVIDUAL` el participante debe existir en `jugadores` (400 si no). `master` con la Fase 2 de jugadores ya está integrado en la rama.
- D-04, fases y rondas (RF-22): `POST /{id}/fases` programa la siguiente fase con sus enfrentamientos y `POST /{id}/fases/{orden}/enfrentamientos/{numero}/ganador` registra el ganador de un enfrentamiento. Solo con el torneo `EN_CURSO` y solo con participantes inscritos. En `ELIMINACION_DIRECTA` la primera ronda incluye a todos los inscritos, cada participante juega una vez por ronda, la siguiente ronda se arma exactamente con los ganadores de la anterior y no se permite ninguna fase después de la final. En `LIGA` un participante puede repetirse en una fase y no se exigen ganadores.
- D-06, clasificación (RF-48): `GET /{id}/clasificacion` calcula la tabla desde los enfrentamientos con ganador (3 puntos por victoria; orden por puntos y menos derrotas; empates comparten posición). Incluye a todos los inscritos. La copia vive en Redis (`torneo:{id}:clasificacion`, TTL 5 min, `ClasificacionCache`): se lee de ahí, se invalida al inscribir, retirar, agregar fase, registrar ganador o eliminar, y si Redis falla se calcula desde MongoDB. La conexión se configura con la variable de entorno `REDIS_URL` (`rediss://default:<token>@host:6379`).
- D-05, partidas asociadas: `POST /{id}/fases/{orden}/enfrentamientos/{numero}/partida` con `{"partidaId"}`. Lee la partida de `PartidaRepository` y exige: torneo `EN_CURSO`, partida `FINALIZADA`, con `torneoId` de este torneo y el mismo videojuego, cuyos participantes (jugadores en `INDIVIDUAL`, equipos en `EQUIPOS`) sean exactamente los dos del enfrentamiento, inscritos, y con un único ganador (`VICTORIA`; un equipo gana si todos sus miembros tienen `VICTORIA`). Ese participante queda como ganador del enfrentamiento, que guarda `partida_id`. Una partida no se asocia a dos enfrentamientos. El endpoint manual de ganador sigue disponible (ligas o torneos sin partidas).
- RF-20: la temporada debe existir y las fechas del torneo deben quedar dentro de su rango (400 si no).
- RF-21: al inscribir, el participante debe existir como jugador (`INDIVIDUAL`) o como equipo (`EQUIPOS`); así un id de jugador no entra en un torneo de equipos ni viceversa.
- 51 pruebas unitarias con mocks (`TorneoServiceTest`).
- Probado con Playwright contra un MongoDB local (no Atlas): CRUD, inscripciones con jugadores reales, transiciones, un torneo de eliminación completo (16 → 8 → 4 → 2 → 1) y concurrencia.

## Pendiente

### Opcional
- Exigir que un equipo inscrito tenga su capitán o miembros válidos (RF-21), según criterio del equipo.

### Hecho el 2026-12-15 (D-05, resto)
- **Asociación automática:** al guardar una partida `FINALIZADA` con `torneoId`, `PartidaService` llama a `TorneoService.asociarPartidaSiCorresponde`. Si hay un enfrentamiento sin ganador entre esos mismos participantes (el de la ronda o jornada más temprana), la asocia con las mismas reglas que el endpoint manual y la clasificación se recalcula (se invalida su caché). Un empate, o una partida sin enfrentamiento que coincida, no se asocia ni falla: queda registrada y puede asociarse a mano.
- **Campeón calculado:** `POST /api/torneos/{id}/finalizar` ya no exige cuerpo. Sin `ganadorId`, el campeón es el ganador de la final (eliminación directa) o el único líder de la clasificación (liga; 409 si hay empate en el primer lugar o nadie ha ganado). Con `ganadorId` se valida igual que antes. El frontend usa «Automático (según resultados)» por defecto.
- Las partidas de torneo registradas **antes** de este cambio no se asociaron solas; siguen sin asociar a menos que se haga con el endpoint manual.

## Riesgos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| **Atlas: el torneo sembrado `Copa GameRest 2026` (`655a…0005`) tenía otro esquema** (estado y formato en texto libre, `inscritos` como objetos, fases con otros nombres). Se normalizó al esquema de la entidad; el original está en la colección `torneos_respaldo_seed`. Sigue sin cumplir las reglas: está EN_CURSO con 1 inscrito y su rival (`…0010`) no está inscrito. Conserva `partida_id` en el enfrentamiento y un campo `clasificacion` embebido que la entidad ignora. | Datos de demostración inconsistentes; `fecha_inicio` se ve un día antes por la zona horaria. | Borrarlo o completarlo cuando el equipo defina los datos de prueba. |
| El ganador de un enfrentamiento aún puede enviarlo el cliente con el endpoint manual. | Un resultado mal reportado se acepta. | Usar la asociación de partida; restringir o quitar el endpoint manual cuando el equipo lo decida. |
| `DELETE` borra físicamente el torneo. | Se pierde el torneo sin rastro, a diferencia de videojuegos, que se desactiva. | Confirmar con el equipo si debe ser un borrado lógico. |
| **La contraseña de Atlas sigue en el historial de git** (desde la rama `fixes` ya no está en `application.properties`). | Cualquiera con acceso al repo puede entrar a la base de datos. | El dueño de la cuenta de Atlas debe rotar la contraseña y repartir la nueva por privado (`MONGODB_URI` en `.env`). |
| Sin índices (la creación automática está desactivada por defecto). | Consultas más lentas al crecer los torneos. | Crear índices sobre `estado` y `videojuego_id` cuando haya volumen. |

## Correcciones transversales (rama `fixes`)

- **Modelo de documentos:** `Jugador`, `Equipo`, `Partida`, `EstadisticaTemporada` y `Torneo` escriben snake_case y referencias como `ObjectId`, igual que los datos de Atlas. `MapeoDocumentosTest` lo comprueba. Los 6 documentos que no seguían el modelo se migraron; los originales están en la colección `respaldo_fixes_20261212`.
- **Sesión obligatoria al escribir (RF-07):** todo `POST`, `PUT`, `PATCH` y `DELETE` en `/api` pide `Authorization: Bearer <token>`, salvo `/api/jugadores/registro` y `/api/jugadores/login`. En Swagger, botón **Authorize**. Solo el capitán agrega o retira miembros y cambia la capitanía, y el creador de un equipo debe ser su capitán.
- **Errores:** respuesta única `ProblemDetail` (`status`, `title`, `detail`) en `ManejadorErrores`: 400 reglas y campos inválidos (con `errores` por campo), 401 credenciales, 403 permisos, 404 no encontrado, 409 duplicados.
- **Configuración:** la URI de Atlas se lee de `MONGODB_URI` en `.env` (ver `.env.example`).
