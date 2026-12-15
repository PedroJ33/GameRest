# Datos de demostración (Atlas `gamerest_db`)

Creados el 2026-12-14 por la API REST para mostrar el sistema. **No se borran.** Todos los jugadores demo usan el correo `<alias en minúsculas, sin _>@demo.gamerest.com` y la contraseña `Demo1234!` (ej.: `aztecapro@demo.gamerest.com`).

| Qué | Cantidad / detalle |
|---|---|
| Jugadores | 19 (AztecaPro, LunaRoja_MX, NovaStrike, PampaFlash, GauchoSniper, SurDragon, CondorVeloz, Inti_Gamer, OncaBR, ZorroAndino, CaferoPro, MonserrateX, IberoWolf, TitanBR, NieblaGG, Quetzal_Rey, TangoFury, KunturAim, SolNaciente) |
| Videojuegos nuevos | Valorant, Rocket League, League of Legends (con métricas de partida) |
| Equipos | Lobos del Norte, Pampa Gaming, Cóndor Elite, Andes Rising, Quetzal Rangers, Tango Storm |
| Logros | 5 (se otorgan solos al registrar partidas) |
| Partidas | 126 en total (incluye las previas), casi todas `FINALIZADA` en la temporada 2026 - S2 (octubre a 13 de diciembre) |
| Comunidad | seguidores entre jugadores, 3 solicitudes de ingreso (aceptada, rechazada, pendiente), reseñas de todos los videojuegos |
| Redis | 2 partidas en curso (una con marcador parcial), 1 jugador esperando en la cola de League of Legends |

## Torneos (uno por estado)

| Torneo | Formato | Estado |
|---|---|---|
| Copa Andes de Valorant | eliminación directa, 8 equipos (cuartos, semis y final) | FINALIZADO, campeón Quetzal Rangers |
| Liga Apex Temporada 2026 | liga individual, 16 jugadores, 3 jornadas | FINALIZADO, campeón NieblaGG |
| Liga Relámpago de Rocket League | liga individual, 16 jugadores | EN_CURSO (2 jornadas jugadas, la 3.ª programada) |
| Torneo Apertura de Counter-Strike 2 | eliminación directa por equipos | INSCRIPCIONES (2 equipos), temporada 2027 |
| Copa Relámpago (cancelada) | liga individual | CANCELADO |
| Liga Invitacional de Apex | liga individual | FINALIZADO **sin enfrentamientos programados** (ver abajo) |

## Cosas que conviene saber

- **Mínimos para iniciar un torneo:** 8 inscritos en torneos por equipos y 16 en individuales. La eliminación directa además exige potencia de 2.
- **La clasificación de una liga sale de los enfrentamientos programados** (fases), no de las partidas sueltas. Una partida con `torneoId` que no se asocia a un enfrentamiento no suma a la clasificación, aunque sí al ranking en vivo de Redis.
- **«Liga Invitacional de Apex»** quedó finalizada sin jornadas por un primer intento de carga; su campeón (PampaFlash) es arbitrario. Para mostrar una liga con resultados reales usa «Liga Apex Temporada 2026». «Copa GameRest 2026», «Colombia Warriors» y «Elite Gamers» ya existían.
- Los rankings en vivo de Redis se llenan al registrar cada partida; si Redis se vacía, el botón «Reconstruir desde MongoDB» de la pantalla Rankings los recalcula.
- **Estadísticas por temporada (RF-27):** las partidas registradas ahora las actualizan solas. Las cargadas antes se rellenaron el 2026-12-15 con `POST /api/estadisticas-temporada/rellenar`, que solo crea los registros que faltan y no toca los existentes (por eso la fila original de ShadowPlayer, sembrada con 40 partidas, no suma las partidas demo).
