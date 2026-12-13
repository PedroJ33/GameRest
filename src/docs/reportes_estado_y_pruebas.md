# Reportes (J-07 a J-15): estado, pruebas y decisiones

Rama: `feature/reportes` (sale de `feature/redis`; usa la caché de J-06).

## Qué está hecho

| Tarea | RF | Ruta | Parámetros |
|---|---|---|---|
| J-07 | RF-41 | `GET /api/reportes/top-victorias` | `limite` (10), `videojuego`, `temporada` |
| J-08 | RF-42 | `GET /api/reportes/juegos-populares` | `limite` (10), `temporada` |
| J-09 | RF-43 | `GET /api/reportes/rendimiento-temporada` | `temporada`, `tipo` (`jugador` / `equipo`), `videojuego` |
| J-10 | RF-44 | `GET /api/reportes/mejores-equipos` | `limite` (10), `videojuego`, `temporada` |
| J-11 | RF-45 | `GET /api/reportes/estadisticas-genero` | `temporada` |
| J-12 | RF-46 | `GET /api/reportes/partidas` | `desde`, `hasta` (yyyy-MM-dd, inclusivo), `videojuego`, `pagina` (0), `tamano` (20) |
| J-13 | RF-47 | `GET /api/jugadores/{id}/evolucion` | `videojuego` |
| J-14 | RF-48 | `GET /api/torneos/{id}/clasificacion` | — (hecho por Dilan en D-06, ya con copia en Redis) |
| J-15 | RF-49 | `GET /api/reportes/clasificador-jugadores` | `criterio` (`pais`, `plataforma`, `genero`, `nivel`, `habilidad`) |
| J-06 | RF-40 | `DELETE /api/reportes/cache` | Vacía la caché de reportes (requiere sesión) |

Los filtros `videojuego`, `temporada` e `id` son ids de MongoDB; un id mal formado da 400. Los porcentajes van de 0 a 100 con dos decimales.

Cada respuesta trae la cabecera `X-Cache`: `MISS` si se calculó en MongoDB y `HIT` si vino de Redis.

## Cómo se calcula cada reporte

Todos salen de la colección `partidas`, solo con `estado: "FINALIZADA"` (una partida en curso o cancelada no cuenta), salvo RF-49, que lee `jugadores`. Así los números no dependen de contadores que otro módulo tenga que mantener.

- **RF-41:** una fila por jugador con sus participaciones, victorias, empates y derrotas; orden por victorias y, si empatan, por menos partidas.
- **RF-42:** por videojuego: partidas, jugadores únicos y **horas-jugador** (duración × participantes / 60, igual que `horas_jugadas` del jugador).
- **RF-43:** por temporada, ordenado por fecha de inicio. `tipo=jugador`: participaciones, victorias, jugadores distintos y promedio de cada métrica numérica. `tipo=equipo`: igual, pero por equipo y partida (un equipo gana si alguno de sus miembros tiene `VICTORIA`).
- **RF-44:** por equipo: partidas, victorias, derrotas, efectividad y torneos ganados (`torneos` con `estado: FINALIZADO` y `ganador_id` = el equipo). Orden: victorias, torneos ganados, efectividad.
- **RF-45:** por `videojuegos.genero`: videojuegos, partidas, jugadores únicos y duración promedio.
- **RF-46:** partidas (cualquier estado) entre `desde` y `hasta`, en orden cronológico, paginadas. `desde > hasta` → 400.
- **RF-47:** por temporada en la que jugó: partidas, victorias, derrotas, empates, porcentaje, **variación** frente a la temporada anterior, métricas promedio y `puntajeHabilidad` de `estadisticas_temporada` si existe (si no, `null`).
- **RF-49:** grupos con cantidad de jugadores y promedios de sus estadísticas globales. `habilidad` usa rangos de 500 puntos (`0-499`, `500-999`, …, `2000+`).

### Caché (J-06)

| Reporte | Se invalida al guardar o borrar en |
|---|---|
| RF-41 | `partidas`, `jugadores` |
| RF-42, RF-45 | `partidas`, `videojuegos` |
| RF-43 | `partidas`, `temporadas` |
| RF-44 | `partidas`, `equipos`, `torneos` |
| RF-46 | `partidas` |
| RF-47 | `partidas`, `temporadas`, `estadisticas_temporada` |
| RF-49 | `jugadores` |

TTL: `gamerest.reportes.cache-ttl` (10 min).

## Pruebas obligatorias 5 a 7

**5. Probar la caché.** Pedir dos veces `GET /api/reportes/top-victorias`: la primera trae `X-Cache: MISS`, la segunda `HIT`. Registrar una partida y repetir: `MISS` y el dato nuevo incluido. `GET /api/reportes/clasificador-jugadores?criterio=pais` sigue en `HIT`, porque no lee `partidas`.

**6. Ejecutar los nueve reportes** con las rutas de la tabla.

**7. Comprobar contra MongoDB.** En Compass, pestaña *Aggregations* de `partidas`, pegar la tubería del reporte y comparar. Por ejemplo, RF-41 (cambiar el id):

```json
[
  {"$match": {"estado": "FINALIZADA", "videojuego_id": {"$oid": "<videojuegoId>"}}},
  {"$unwind": "$participantes"},
  {"$group": {
    "_id": "$participantes.jugador_id",
    "partidas": {"$sum": 1},
    "victorias": {"$sum": {"$cond": [{"$eq": [{"$toUpper": "$participantes.resultado"}, "VICTORIA"]}, 1, 0]}}
  }},
  {"$sort": {"victorias": -1, "partidas": 1}}
]
```

RF-45 (por género):

```json
[
  {"$match": {"estado": "FINALIZADA"}},
  {"$lookup": {"from": "videojuegos", "localField": "videojuego_id", "foreignField": "_id", "as": "v"}},
  {"$unwind": "$v"},
  {"$group": {"_id": "$v.genero", "partidas": {"$sum": 1}, "duracion": {"$avg": "$duracion_min"}}}
]
```

Las demás tuberías están en `ReporteService`, escritas con los mismos nombres de campo.

### Resultado de la verificación

Con MongoDB y Redis locales (Docker), datos sembrados por la API (8 jugadores, 2 videojuegos, 2 temporadas, 2 equipos, 18 partidas y un torneo finalizado), un script ejecutó los nueve reportes y recalculó cada resultado en Python a partir de los documentos crudos de MongoDB. Las **23 comprobaciones** coincidieron:

- RF-41 a RF-45 y RF-49: mismos conteos, sumas y promedios por grupo.
- RF-46: total, páginas, orden cronológico y 400 con `desde > hasta`.
- RF-47: partidas y victorias por temporada y variación entre temporadas; 404 con un jugador inexistente.
- Caché: `MISS` → `HIT` → `MISS` tras registrar una partida; un reporte de otra colección conserva su `HIT`.

Pruebas unitarias: `ReporteServiceTest` (validaciones) y `ReporteCacheTest`.

## Decisiones

- **Solo partidas `FINALIZADA`** en las estadísticas; RF-46 lista todos los estados porque es una consulta de partidas, no de rendimiento.
- **RF-48** ya existe (Dilan, D-06): `GET /api/torneos/{id}/clasificacion` con copia en Redis. No se duplicó.
- **`estadisticas_temporada` está vacía** porque todavía no se llena al cerrar una temporada. RF-43 y RF-47 se calculan desde `partidas`; RF-47 muestra el puntaje de habilidad cuando esa colección tenga datos.
- **Evolución en `/api/jugadores/{id}/evolucion`** con un controlador aparte (`EvolucionController`), para no tocar `JugadorController`.

## Riesgos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| `puntaje_habilidad`, `nivel` y las estadísticas globales del jugador aún no se actualizan solas en `master` (la rama de logros de Dilan las actualiza al finalizar partidas). | RF-49 agrupa con ceros hasta que se una esa rama. | El reporte no cambia: lee lo que haya en `jugadores`. |
| Las escrituras de torneos usan `updateFirst` y no generan eventos. | RF-44 puede mostrar torneos ganados viejos hasta 10 min. | TTL de la caché o `DELETE /api/reportes/cache`. |
| Sin índices en `partidas`. | Los reportes se vuelven lentos con mucho volumen. | Índices en `estado`, `videojuego_id`, `temporada_id`, `fecha` y `participantes.jugador_id`. |
