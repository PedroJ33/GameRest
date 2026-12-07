# Torneos (D-01 a D-03): pendientes y riesgos

Rama: `feature/torneos_impl`

## Qué está hecho
- Entidad `Torneo` y CRUD en `/api/torneos` (filtros `estado` y `videojuegoId`).
- Inscripción y retiro de participantes en `/api/torneos/{id}/inscritos`.
- Edición y eliminación solo en estado `INSCRIPCIONES`; videojuego y tipo no se pueden cambiar.
- 6 pruebas unitarias con mocks (`TorneoServiceTest`).

## Pendiente

### Depende de otras entidades (aún no existen)
| Qué falta | RF | Cuándo |
|---|---|---|
| Validar que la temporada exista y que las fechas del torneo estén dentro de su rango | RF-20 | Cuando exista `Temporada` (ver comentario en `TorneoService.validar`) |
| Validar que el jugador o equipo inscrito exista | RF-21 | Cuando existan `Jugador` y `Equipo` |
| Validar que el participante coincida con el tipo del torneo (jugadores en INDIVIDUAL, equipos en EQUIPOS) | RF-21 | Igual que arriba |
| Exigir que un equipo inscrito tenga su capitán o miembros válidos | RF-21 | Opcional, según criterio del equipo |

### Tareas siguientes de mi bloque
- **D-04:** fases y rondas (estructura embebida `fases`).
- **D-05:** asociar partidas al torneo (mismo videojuego, participantes inscritos).
- **D-06:** tabla de posiciones (`clasificacion`) y su copia en Redis.
- **D-07:** transiciones de estado `INSCRIPCIONES → EN_CURSO → FINALIZADO`. Hoy no hay forma de salir de `INSCRIPCIONES`, así que el torneo nunca inicia.
- Al finalizar: registrar ganador y actualizar "torneos ganados" y logros (RF-24).
- Endpoint `GET /api/torneos/{id}/clasificacion` (RF-48).

## Riesgos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| **No se ha probado contra MongoDB Atlas ni con la app arrancada.** Solo compila y pasa pruebas con mocks. | Las consultas atómicas (`$addToSet`, `$pull`, filtro por estado) podrían comportarse distinto a lo esperado. | Probar los 7 endpoints con Swagger o Postman antes de seguir. |
| Se pueden inscribir ids inventados mientras no se valide la existencia. | Datos basura en `inscritos` que luego rompen la clasificación. | Cerrar los pendientes de RF-21 apenas existan las entidades. |
| Torneos con temporada inexistente o fechas fuera de rango. | Incumple RF-20 y puede afectar el cierre de temporada (RF-26). | Igual: validar cuando exista `Temporada`. |
| Errores con `ResponseStatusException` (404/409/400), distinto al resto del proyecto, que usa `IllegalArgumentException` y devuelve 500. | Respuestas de error inconsistentes entre módulos. | Acordar con el equipo un manejador global (`@RestControllerAdvice`) y unificar. |
| `DELETE` borra físicamente el torneo. | Se pierde el torneo sin rastro, a diferencia de videojuegos, que se desactiva. | Confirmar con el equipo si debe ser un borrado lógico. |
| Sin índices (la creación automática está desactivada por defecto). | Consultas más lentas al crecer los torneos. | Crear índices sobre `estado` y `videojuego_id` cuando haya volumen. |
| **Credenciales de Atlas en texto plano** en `application.properties`, que no está ignorado por git. | Cualquiera con acceso al repo puede entrar a la base de datos; ya están en el historial. | Moverlas a una variable de entorno y rotar la contraseña. |
| `gradlew` sin permiso de ejecución. | Falla `./gradlew` en Linux. | Usar `bash gradlew` o `chmod +x gradlew`. |
