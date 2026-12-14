package com.example.gamerest.service;

import com.example.gamerest.dto.JugadorResponse;
import com.example.gamerest.dto.MiembroEquipoRequest;
import com.example.gamerest.entity.Equipo;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.repository.EquipoRepository;
import com.example.gamerest.repository.JugadorRepository;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

// Comunidad: seguimiento entre jugadores (RF-32) y solicitudes de
// ingreso a equipos (RF-33).
@Service
public class ComunidadService {

    private final JugadorRepository jugadorRepository;
    private final EquipoRepository equipoRepository;
    private final JugadorService jugadorService;
    private final EquipoService equipoService;
    private final MongoTemplate mongoTemplate;

    public ComunidadService(
            JugadorRepository jugadorRepository,
            EquipoRepository equipoRepository,
            JugadorService jugadorService,
            EquipoService equipoService,
            MongoTemplate mongoTemplate
    ) {
        this.jugadorRepository = jugadorRepository;
        this.equipoRepository = equipoRepository;
        this.jugadorService = jugadorService;
        this.equipoService = equipoService;
        this.mongoTemplate = mongoTemplate;
    }

    // ---------- Seguimiento (RF-32) ----------

    public void seguir(String seguidorId, String objetivoId) {
        if (seguidorId.equals(objetivoId)) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "Un jugador no puede seguirse a sí mismo");
        }
        obtenerJugador(objetivoId);

        // El filtro "siguiendo $ne" va en la escritura: dos peticiones
        // simultáneas no agregan al mismo jugador dos veces.
        if (mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(seguidorId)
                        .and("siguiendo").ne(objetivoId)),
                new Update().push("siguiendo", objetivoId),
                Jugador.class
        ).getMatchedCount() == 0) {
            obtenerJugador(seguidorId);
            throw new ResponseStatusException(
                    CONFLICT, "Ya sigues a este jugador");
        }
    }

    public void dejarDeSeguir(String seguidorId, String objetivoId) {
        if (mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(seguidorId)
                        .and("siguiendo").is(objetivoId)),
                new Update().pull("siguiendo", objetivoId),
                Jugador.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    NOT_FOUND, "No sigues a este jugador");
        }
    }

    public List<JugadorResponse> siguiendo(String jugadorId) {
        List<String> ids = obtenerJugador(jugadorId).getSiguiendo();
        return jugadorRepository.findAllById(ids).stream()
                .map(jugadorService::convertirAResponse)
                .toList();
    }

    public List<JugadorResponse> seguidores(String jugadorId) {
        obtenerJugador(jugadorId);
        return mongoTemplate.find(
                        Query.query(Criteria.where("siguiendo").is(jugadorId)),
                        Jugador.class)
                .stream()
                .map(jugadorService::convertirAResponse)
                .toList();
    }

    // ---------- Solicitudes de ingreso (RF-33) ----------

    public Equipo.Solicitud solicitarIngreso(String equipoId, String jugadorId) {
        obtenerEquipo(equipoId);
        obtenerJugador(jugadorId);

        boolean tieneEquipo = equipoRepository.findByMiembrosJugadorId(jugadorId)
                .stream()
                .anyMatch(e -> e.getMiembros().stream().anyMatch(m ->
                        m.getJugadorId().equals(jugadorId)
                                && m.getFechaSalida() == null));
        if (tieneEquipo) {
            throw new ResponseStatusException(
                    CONFLICT, "Ya perteneces a un equipo");
        }

        Equipo.Solicitud solicitud = new Equipo.Solicitud(
                jugadorId, Equipo.Solicitud.Estado.PENDIENTE,
                LocalDateTime.now(), null);

        // Una sola pendiente por jugador y equipo, garantizado en la escritura
        if (mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(equipoId)
                        .and("solicitudes").not().elemMatch(pendienteDe(jugadorId))),
                new Update().push("solicitudes", solicitud),
                Equipo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT, "Ya tienes una solicitud pendiente en este equipo");
        }
        return solicitud;
    }

    public List<Equipo.Solicitud> listarPendientes(String equipoId) {
        return obtenerEquipo(equipoId).getSolicitudes().stream()
                .filter(s -> s.getEstado() == Equipo.Solicitud.Estado.PENDIENTE)
                .toList();
    }

    // Si el jugador ya no puede ingresar (entró a otro equipo), agregarMiembro
    // lo rechaza y la solicitud sigue pendiente. Las pendientes en otros
    // equipos no se tocan.
    public Equipo.Solicitud aceptar(
            String equipoId, String jugadorId, String capitanId
    ) {
        validarCapitan(obtenerEquipo(equipoId), capitanId);
        validarPendiente(equipoId, jugadorId);

        equipoService.agregarMiembro(
                equipoId, new MiembroEquipoRequest(jugadorId, "JUGADOR"), capitanId);

        return responder(equipoId, jugadorId, Equipo.Solicitud.Estado.ACEPTADA);
    }

    public Equipo.Solicitud rechazar(
            String equipoId, String jugadorId, String capitanId
    ) {
        validarCapitan(obtenerEquipo(equipoId), capitanId);
        return responder(equipoId, jugadorId, Equipo.Solicitud.Estado.RECHAZADA);
    }

    // ---------- Auxiliares ----------

    private Criteria pendienteDe(String jugadorId) {
        return Criteria.where("jugadorId").is(jugadorId)
                .and("estado").is(Equipo.Solicitud.Estado.PENDIENTE);
    }

    private void validarPendiente(String equipoId, String jugadorId) {
        if (mongoTemplate.exists(
                Query.query(Criteria.where("_id").is(equipoId)
                        .and("solicitudes").elemMatch(pendienteDe(jugadorId))),
                Equipo.class)) {
            return;
        }
        throw new ResponseStatusException(
                NOT_FOUND, "No hay una solicitud pendiente de ese jugador");
    }

    // Pasa de PENDIENTE a su estado final de forma atómica
    private Equipo.Solicitud responder(
            String equipoId, String jugadorId, Equipo.Solicitud.Estado estado
    ) {
        if (mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(equipoId)
                        .and("solicitudes").elemMatch(pendienteDe(jugadorId))),
                new Update()
                        .set("solicitudes.$.estado", estado)
                        .set("solicitudes.$.fechaRespuesta", LocalDateTime.now()),
                Equipo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    NOT_FOUND, "No hay una solicitud pendiente de ese jugador");
        }

        List<Equipo.Solicitud> todas = obtenerEquipo(equipoId).getSolicitudes();
        return todas.stream()
                .filter(s -> s.getJugadorId().equals(jugadorId))
                .reduce((primera, ultima) -> ultima)
                .orElseThrow();
    }

    private void validarCapitan(Equipo equipo, String jugadorId) {
        if (!equipo.getCapitanId().equals(jugadorId)) {
            throw new ResponseStatusException(FORBIDDEN,
                    "Solo el capitán puede responder solicitudes");
        }
    }

    private Jugador obtenerJugador(String id) {
        return jugadorRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "Jugador no encontrado"));
    }

    private Equipo obtenerEquipo(String id) {
        return equipoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "Equipo no encontrado"));
    }
}
