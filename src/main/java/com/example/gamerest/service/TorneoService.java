package com.example.gamerest.service;

import com.example.gamerest.dto.PosicionResponse;
import com.example.gamerest.dto.TorneoRequest;
import com.example.gamerest.dto.TorneoResponse;
import com.example.gamerest.entity.Equipo;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.entity.Temporada;
import com.example.gamerest.entity.Torneo;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.dto.FaseRequest;
import com.example.gamerest.repository.EquipoRepository;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.PartidaRepository;
import com.example.gamerest.repository.TemporadaRepository;
import com.example.gamerest.repository.TorneoRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class TorneoService {

    private static final int MIN_INSCRITOS_INDIVIDUAL = 16;
    private static final int MIN_INSCRITOS_EQUIPOS = 8;
    private static final int PUNTOS_POR_VICTORIA = 3;
    private static final int PUNTOS_POR_EMPATE = 1;

    private final TorneoRepository torneoRepository;
    private final VideojuegoRepository videojuegoRepository;
    private final JugadorRepository jugadorRepository;
    private final EquipoRepository equipoRepository;
    private final TemporadaRepository temporadaRepository;
    private final PartidaRepository partidaRepository;
    private final MongoTemplate mongoTemplate;
    private final ClasificacionCache clasificacionCache;
    private final LogroService logroService;
    private final ReporteCache reporteCache;

    public TorneoService(
            TorneoRepository torneoRepository,
            VideojuegoRepository videojuegoRepository,
            JugadorRepository jugadorRepository,
            EquipoRepository equipoRepository,
            TemporadaRepository temporadaRepository,
            PartidaRepository partidaRepository,
            MongoTemplate mongoTemplate,
            ClasificacionCache clasificacionCache,
            LogroService logroService,
            ReporteCache reporteCache
    ) {
        this.torneoRepository = torneoRepository;
        this.videojuegoRepository = videojuegoRepository;
        this.jugadorRepository = jugadorRepository;
        this.equipoRepository = equipoRepository;
        this.temporadaRepository = temporadaRepository;
        this.partidaRepository = partidaRepository;
        this.mongoTemplate = mongoTemplate;
        this.clasificacionCache = clasificacionCache;
        this.logroService = logroService;
        this.reporteCache = reporteCache;
    }

    // ---------- CRUD ----------

    // Crear torneo (siempre inicia en INSCRIPCIONES)
    public TorneoResponse crear(TorneoRequest request) {

        validar(request);

        Torneo torneo = new Torneo();
        torneo.setNombre(request.getNombre());
        torneo.setVideojuegoId(request.getVideojuegoId());
        torneo.setTemporadaId(request.getTemporadaId());
        torneo.setFechaInicio(request.getFechaInicio());
        torneo.setFechaFin(request.getFechaFin());
        torneo.setFormato(request.getFormato());
        torneo.setTipo(request.getTipo());
        torneo.setEstado(Torneo.Estado.INSCRIPCIONES);
        torneo.setInscritos(new ArrayList<>());

        return convertirRespuesta(torneoRepository.save(torneo));
    }

    // Listar torneos con filtros opcionales
    public List<TorneoResponse> listar(
            Torneo.Estado estado,
            String videojuegoId
    ) {
        List<Torneo> torneos;

        if (estado != null && videojuegoId != null) {
            torneos = torneoRepository
                    .findByEstadoAndVideojuegoId(estado, videojuegoId);
        } else if (estado != null) {
            torneos = torneoRepository.findByEstado(estado);
        } else if (videojuegoId != null) {
            torneos = torneoRepository.findByVideojuegoId(videojuegoId);
        } else {
            torneos = torneoRepository.findAll();
        }

        return torneos.stream().map(this::convertirRespuesta).toList();
    }

    public TorneoResponse buscarPorId(String id) {
        return convertirRespuesta(obtenerTorneo(id));
    }

    // Actualizar datos editables; solo mientras está en INSCRIPCIONES
    public TorneoResponse actualizar(String id, TorneoRequest request) {

        Torneo torneo = obtenerTorneo(id);

        validar(request);

        if (!torneo.getVideojuegoId().equals(request.getVideojuegoId())
                || torneo.getTipo() != request.getTipo()) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "El videojuego y el tipo de torneo no se pueden modificar"
            );
        }

        // Se actualizan solo los campos editables y se exige el estado en la
        // misma operación, para no pisar inscripciones concurrentes.
        Update cambios = new Update()
                .set("nombre", request.getNombre())
                .set("temporadaId", request.getTemporadaId())
                .set("fechaInicio", request.getFechaInicio())
                .set("fechaFin", request.getFechaFin())
                .set("formato", request.getFormato());

        if (mongoTemplate.updateFirst(
                enInscripciones(id), cambios, Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "Solo se puede modificar un torneo en inscripciones"
            );
        }

        return convertirRespuesta(obtenerTorneo(id));
    }

    // Eliminar; solo mientras está en INSCRIPCIONES
    public void eliminar(String id) {

        obtenerTorneo(id);

        if (mongoTemplate.remove(
                enInscripciones(id), Torneo.class
        ).getDeletedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "Solo se puede eliminar un torneo en inscripciones"
            );
        }

        clasificacionCache.invalidar(id);
    }

    // ---------- Inscripciones ----------

    public TorneoResponse inscribir(String id, String participanteId) {

        Torneo torneo = obtenerTorneo(id);

        if (torneo.getInscritos().contains(participanteId)) {
            throw new ResponseStatusException(
                    CONFLICT, "El participante ya está inscrito"
            );
        }

        // El participante es un jugador (INDIVIDUAL) o un equipo (EQUIPOS) y
        // debe existir; así un id de jugador no entra en un torneo de equipos.
        if (torneo.getTipo() == Torneo.Tipo.INDIVIDUAL
                && !jugadorRepository.existsById(participanteId)) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "El jugador no existe"
            );
        }
        if (torneo.getTipo() == Torneo.Tipo.EQUIPOS
                && !equipoRepository.existsById(participanteId)) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "El equipo no existe"
            );
        }

        // $addToSet con el filtro de estado y de no-inscrito en la misma
        // operación: evita duplicados e inscripciones tardías por concurrencia.
        Query query = enInscripciones(id)
                .addCriteria(Criteria.where("inscritos").ne(participanteId));

        if (mongoTemplate.updateFirst(
                query,
                new Update().addToSet("inscritos", participanteId),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "No se aceptan inscripciones: el torneo ya inició "
                            + "o el participante ya está inscrito"
            );
        }

        clasificacionCache.invalidar(id);
        return convertirRespuesta(obtenerTorneo(id));
    }

    public TorneoResponse retirarInscripcion(String id, String participanteId) {

        Torneo torneo = obtenerTorneo(id);

        if (!torneo.getInscritos().contains(participanteId)) {
            throw new ResponseStatusException(
                    NOT_FOUND, "El participante no está inscrito"
            );
        }

        if (mongoTemplate.updateFirst(
                enInscripciones(id),
                new Update().pull("inscritos", participanteId),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "No se puede retirar la inscripción: el torneo ya inició"
            );
        }

        clasificacionCache.invalidar(id);
        return convertirRespuesta(obtenerTorneo(id));
    }

    // ---------- Ciclo de vida ----------

    // INSCRIPCIONES -> EN_CURSO (requiere un mínimo de inscritos)
    public TorneoResponse iniciar(String id) {

        Torneo torneo = obtenerTorneo(id);

        if (torneo.getEstado() != Torneo.Estado.INSCRIPCIONES) {
            throw new ResponseStatusException(
                    CONFLICT, "Solo se puede iniciar un torneo en inscripciones"
            );
        }

        int minimo = torneo.getTipo() == Torneo.Tipo.EQUIPOS
                ? MIN_INSCRITOS_EQUIPOS
                : MIN_INSCRITOS_INDIVIDUAL;

        if (torneo.getInscritos().size() < minimo) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "Se necesitan al menos " + minimo
                            + " inscritos para iniciar el torneo"
            );
        }

        int inscritos = torneo.getInscritos().size();
        boolean eliminacion =
                torneo.getFormato() == Torneo.Formato.ELIMINACION_DIRECTA;

        // Sin byes: la eliminación directa necesita 2^n participantes
        if (eliminacion && Integer.bitCount(inscritos) != 1) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "La eliminación directa requiere una cantidad de inscritos "
                            + "potencia de 2 (8, 16, 32...); hay " + inscritos
            );
        }

        // El filtro repite el estado y el mínimo (o la cantidad exacta en
        // eliminación) para que un retiro o inscripción simultáneos no dejen
        // el torneo en un estado inválido.
        Query query = conEstado(id, Torneo.Estado.INSCRIPCIONES)
                .addCriteria(eliminacion
                        ? Criteria.where("inscritos").size(inscritos)
                        : Criteria.where("inscritos." + (minimo - 1)).exists(true));

        if (mongoTemplate.updateFirst(
                query,
                new Update().set("estado", Torneo.Estado.EN_CURSO),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT, "No se pudo iniciar el torneo, intenta de nuevo"
            );
        }

        return convertirRespuesta(obtenerTorneo(id));
    }

    // EN_CURSO -> FINALIZADO. Sin ganador en la petición, el campeón se
    // calcula (RF-24); con ganador, debe estar inscrito y ser el campeón real.
    public TorneoResponse finalizar(String id, String ganadorId) {

        Torneo torneo = obtenerTorneo(id);

        if (torneo.getEstado() != Torneo.Estado.EN_CURSO) {
            throw new ResponseStatusException(
                    CONFLICT, "Solo se puede finalizar un torneo en curso"
            );
        }

        if (ganadorId == null || ganadorId.isBlank()) {
            ganadorId = calcularCampeon(torneo);
        }

        if (!torneo.getInscritos().contains(ganadorId)) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "El ganador debe ser un participante inscrito"
            );
        }

        validarCampeon(torneo, ganadorId);

        if (mongoTemplate.updateFirst(
                conEstado(id, Torneo.Estado.EN_CURSO),
                new Update()
                        .set("estado", Torneo.Estado.FINALIZADO)
                        .set("ganadorId", ganadorId),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT, "El torneo ya no está en curso"
            );
        }

        registrarTorneoGanado(torneo, ganadorId);

        return convertirRespuesta(obtenerTorneo(id));
    }

    // Campeón según los resultados: en eliminación directa, el ganador de la
    // final; en liga, quien encabeza la clasificación. Si aún no se puede
    // decidir (final sin jugar, liga sin resultados o empate en el primer
    // lugar) responde 409 y el cliente debe indicar el ganador.
    private String calcularCampeon(Torneo torneo) {

        if (torneo.getFormato() == Torneo.Formato.ELIMINACION_DIRECTA) {
            List<Torneo.Fase> fases = fasesDe(torneo);
            Torneo.Fase ultima =
                    fases.isEmpty() ? null : fases.get(fases.size() - 1);

            if (ultima == null || ultima.getEnfrentamientos().size() != 1
                    || ultima.getEnfrentamientos().get(0).getGanadorId() == null) {
                throw new ResponseStatusException(
                        CONFLICT,
                        "No se puede finalizar: la final aún no se ha jugado"
                );
            }
            return ultima.getEnfrentamientos().get(0).getGanadorId();
        }

        List<PosicionResponse> lideres = calcularClasificacion(torneo).stream()
                .filter(f -> f.posicion() == 1)
                .toList();

        if (lideres.size() != 1 || lideres.get(0).ganados() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "No hay un único líder en la clasificación: indica el ganador"
            );
        }
        return lideres.get(0).participanteId();
    }

    // D-05: al finalizar una partida de torneo, la asocia sola al primer
    // enfrentamiento sin ganador entre esos mismos participantes (la ronda o
    // jornada más temprana pendiente) y recalcula la clasificación. Si no hay
    // enfrentamiento que coincida, o la partida no decide un ganador (empate),
    // no hace nada: la partida queda registrada y puede asociarse a mano.
    // Devuelve true si la asoció.
    public boolean asociarPartidaSiCorresponde(Partida partida) {

        if (partida.getTorneoId() == null
                || partida.getEstado() != Partida.EstadoPartida.FINALIZADA) {
            return false;
        }

        Torneo torneo = torneoRepository.findById(partida.getTorneoId())
                .orElse(null);
        if (torneo == null || torneo.getEstado() != Torneo.Estado.EN_CURSO) {
            return false;
        }

        boolean porEquipo = torneo.getTipo() == Torneo.Tipo.EQUIPOS;
        Set<String> participantes = new HashSet<>();
        for (Partida.Participante p : partida.getParticipantes()) {
            String clave = porEquipo ? p.getEquipoId() : p.getJugadorId();
            if (clave == null) {
                return false;
            }
            participantes.add(clave);
        }

        for (Torneo.Fase fase : fasesDe(torneo)) {
            for (Torneo.Enfrentamiento e : fase.getEnfrentamientos()) {
                if (e.getGanadorId() == null && e.getPartidaId() == null
                        && participantes.equals(
                        Set.of(e.getParticipanteAId(), e.getParticipanteBId()))) {
                    try {
                        asociarPartida(torneo.getId(), fase.getOrden(),
                                e.getNumero(), partida.getId());
                        return true;
                    } catch (ResponseStatusException ex) {
                        return false;
                    }
                }
            }
        }
        return false;
    }

    // RF-24: suma un torneo ganado y evalúa logros (RF-30). En torneos de
    // equipos suma al equipo y a sus miembros activos.
    private void registrarTorneoGanado(Torneo torneo, String ganadorId) {

        List<String> jugadores;

        if (torneo.getTipo() == Torneo.Tipo.EQUIPOS) {
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(ganadorId)),
                    new Update().inc("estadisticas.torneosGanados", 1),
                    Equipo.class
            );
            Equipo equipo = equipoRepository.findById(ganadorId).orElse(null);
            jugadores = equipo == null ? List.of() : equipo.getMiembros().stream()
                    .filter(m -> m.getFechaSalida() == null)
                    .map(Equipo.Miembro::getJugadorId)
                    .toList();
        } else {
            jugadores = List.of(ganadorId);
        }

        if (jugadores.isEmpty()) {
            return;
        }

        mongoTemplate.updateMulti(
                Query.query(Criteria.where("_id").in(jugadores)),
                new Update().inc("estadisticas.torneosGanados", 1),
                Jugador.class
        );
        reporteCache.invalidar("jugadores");
        jugadores.forEach(logroService::evaluarLogros);
    }

    // El campeón no lo decide el cliente: en eliminación directa es el
    // ganador de la final; en liga, quien encabeza la clasificación.
    private void validarCampeon(Torneo torneo, String ganadorId) {

        if (torneo.getFormato() == Torneo.Formato.ELIMINACION_DIRECTA) {
            List<Torneo.Fase> fases = fasesDe(torneo);
            Torneo.Fase ultima =
                    fases.isEmpty() ? null : fases.get(fases.size() - 1);

            if (ultima == null || ultima.getEnfrentamientos().size() != 1
                    || ultima.getEnfrentamientos().get(0).getGanadorId() == null) {
                throw new ResponseStatusException(
                        CONFLICT,
                        "No se puede finalizar: la final aún no se ha jugado"
                );
            }

            String campeon = ultima.getEnfrentamientos().get(0).getGanadorId();
            if (!campeon.equals(ganadorId)) {
                throw new ResponseStatusException(
                        BAD_REQUEST,
                        "El campeón debe ser el ganador de la final: " + campeon
                );
            }
            return;
        }

        boolean encabeza = calcularClasificacion(torneo).stream()
                .anyMatch(f -> f.posicion() == 1
                        && f.participanteId().equals(ganadorId));
        if (!encabeza) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "El campeón de una liga debe encabezar la clasificación"
            );
        }
    }

    // ---------- Fases y rondas (D-04 / RF-22) ----------

    // Programa la siguiente fase del torneo con sus enfrentamientos
    public TorneoResponse agregarFase(String id, FaseRequest request) {

        Torneo torneo = obtenerTorneo(id);

        exigirEnCurso(torneo, "programar fases");

        List<Torneo.Fase> fases = fasesDe(torneo);
        int cantidad = fases.size();
        boolean eliminacion =
                torneo.getFormato() == Torneo.Formato.ELIMINACION_DIRECTA;

        Set<String> participantes = new HashSet<>();

        for (FaseRequest.EnfrentamientoRequest e : request.getEnfrentamientos()) {

            if (e.getParticipanteAId().equals(e.getParticipanteBId())) {
                throw new ResponseStatusException(
                        BAD_REQUEST,
                        "Un participante no puede enfrentarse a sí mismo"
                );
            }

            for (String participante :
                    List.of(e.getParticipanteAId(), e.getParticipanteBId())) {

                if (!torneo.getInscritos().contains(participante)) {
                    throw new ResponseStatusException(
                            BAD_REQUEST,
                            "Solo participantes inscritos pueden enfrentarse: "
                                    + participante
                    );
                }

                // En eliminación directa cada participante juega una vez por ronda
                if (!participantes.add(participante) && eliminacion) {
                    throw new ResponseStatusException(
                            BAD_REQUEST,
                            "El participante aparece más de una vez en la fase: "
                                    + participante
                    );
                }
            }
        }

        if (eliminacion && cantidad > 0) {
            validarSiguienteRonda(fases.get(cantidad - 1), participantes);
        }

        // La primera ronda incluye a todos los inscritos (sin byes)
        if (eliminacion && cantidad == 0
                && participantes.size() != torneo.getInscritos().size()) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "La primera ronda de eliminación directa debe incluir a "
                            + "todos los inscritos (" + torneo.getInscritos().size() + ")"
            );
        }

        List<Torneo.Enfrentamiento> enfrentamientos = IntStream
                .range(0, request.getEnfrentamientos().size())
                .mapToObj(i -> {
                    FaseRequest.EnfrentamientoRequest e =
                            request.getEnfrentamientos().get(i);
                    return new Torneo.Enfrentamiento(
                            i + 1,
                            e.getParticipanteAId(),
                            e.getParticipanteBId(),
                            null
                    );
                })
                .toList();

        Torneo.Fase fase = new Torneo.Fase(
                request.getNombre(), cantidad + 1, enfrentamientos
        );

        // La condición sobre el tamaño de `fases` evita que dos fases se
        // programen a la vez con el mismo orden; el estado se vuelve a exigir.
        Criteria sinFases = new Criteria().orOperator(
                Criteria.where("fases").size(0),
                Criteria.where("fases").exists(false)
        );
        Query query = conEstado(id, Torneo.Estado.EN_CURSO)
                .addCriteria(cantidad == 0
                        ? sinFases
                        : Criteria.where("fases").size(cantidad));

        if (mongoTemplate.updateFirst(
                query, new Update().push("fases", fase), Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "El torneo cambió mientras se programaba la fase, "
                            + "intenta de nuevo"
            );
        }

        clasificacionCache.invalidar(id);
        return convertirRespuesta(obtenerTorneo(id));
    }

    // Registra quién ganó un enfrentamiento (una sola vez)
    public TorneoResponse registrarGanadorEnfrentamiento(
            String id, Integer orden, Integer numero, String ganadorId
    ) {
        Torneo torneo = obtenerTorneo(id);

        exigirEnCurso(torneo, "registrar ganadores de enfrentamientos");

        Torneo.Enfrentamiento enfrentamiento = buscarEnfrentamiento(
                torneo, orden, numero);

        if (!ganadorId.equals(enfrentamiento.getParticipanteAId())
                && !ganadorId.equals(enfrentamiento.getParticipanteBId())) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "El ganador debe ser uno de los participantes del enfrentamiento"
            );
        }

        if (enfrentamiento.getGanadorId() != null
                || enfrentamiento.getPartidaId() != null) {
            throw new ResponseStatusException(
                    CONFLICT, "El enfrentamiento ya tiene resultado"
            );
        }

        // El arrayFilter exige que el enfrentamiento siga sin ganador, así
        // dos registros simultáneos no se pisan.
        Update update = new Update()
                .set("fases.$[f].enfrentamientos.$[e].ganadorId", ganadorId)
                .filterArray(Criteria.where("f.orden").is(orden))
                .filterArray(Criteria.where("e.numero").is(numero)
                        .and("e.ganador_id").is(null)
                        .and("e.partida_id").is(null));

        if (mongoTemplate.updateFirst(
                conEstado(id, Torneo.Estado.EN_CURSO), update, Torneo.class
        ).getModifiedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "No se pudo registrar el ganador: el enfrentamiento ya "
                            + "tiene ganador o el torneo cambió"
            );
        }

        clasificacionCache.invalidar(id);
        return convertirRespuesta(obtenerTorneo(id));
    }

    // Asocia una partida finalizada a un enfrentamiento y toma de ella el
    // ganador (D-05, RF-11). La partida debe ser del mismo videojuego, haber
    // sido registrada con este torneo y tener como participantes a los dos
    // del enfrentamiento, inscritos.
    public TorneoResponse asociarPartida(
            String id, Integer orden, Integer numero, String partidaId
    ) {
        Torneo torneo = obtenerTorneo(id);

        exigirEnCurso(torneo, "asociar partidas a enfrentamientos");

        Torneo.Enfrentamiento enfrentamiento = buscarEnfrentamiento(
                torneo, orden, numero);

        if (enfrentamiento.getGanadorId() != null
                || enfrentamiento.getPartidaId() != null) {
            throw new ResponseStatusException(
                    CONFLICT, "El enfrentamiento ya tiene resultado"
            );
        }

        boolean yaAsociada = fasesDe(torneo).stream()
                .flatMap(f -> f.getEnfrentamientos().stream())
                .anyMatch(e -> partidaId.equals(e.getPartidaId()));
        if (yaAsociada) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "La partida ya está asociada a otro enfrentamiento"
            );
        }

        Partida partida = partidaRepository.findById(partidaId)
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "No existe la partida " + partidaId));

        if (!id.equals(partida.getTorneoId())) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "La partida no pertenece a este torneo");
        }
        if (!torneo.getVideojuegoId().equals(partida.getVideojuegoId())) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "La partida es de otro videojuego distinto al del torneo"
            );
        }
        if (partida.getEstado() != Partida.EstadoPartida.FINALIZADA) {
            throw new ResponseStatusException(
                    CONFLICT, "La partida aún no está finalizada");
        }

        String ganadorId = ganadorDePartida(partida, torneo, enfrentamiento);

        // Los arrayFilters exigen que el enfrentamiento siga sin ganador ni
        // partida, así dos asociaciones simultáneas no se pisan. Un empate
        // (solo en liga) queda como partida sin ganador.
        Update update = new Update()
                .set("fases.$[f].enfrentamientos.$[e].partidaId", partidaId)
                .filterArray(Criteria.where("f.orden").is(orden))
                .filterArray(Criteria.where("e.numero").is(numero)
                        .and("e.ganador_id").is(null)
                        .and("e.partida_id").is(null));
        if (ganadorId != null) {
            update.set("fases.$[f].enfrentamientos.$[e].ganadorId", ganadorId);
        }

        if (mongoTemplate.updateFirst(
                conEstado(id, Torneo.Estado.EN_CURSO), update, Torneo.class
        ).getModifiedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "No se pudo asociar la partida: el enfrentamiento ya "
                            + "tiene ganador o el torneo cambió"
            );
        }

        clasificacionCache.invalidar(id);
        return convertirRespuesta(obtenerTorneo(id));
    }

    // Ganador según la partida. En torneos INDIVIDUAL compiten jugadores; en
    // EQUIPOS, equipos, y un equipo gana si todos sus miembros tienen
    // resultado individual VICTORIA. Valida que compitieron exactamente los
    // dos del enfrentamiento, inscritos, con un único ganador. En una liga
    // también vale un empate (todos EMPATE): devuelve null, sin ganador.
    private String ganadorDePartida(
            Partida partida, Torneo torneo, Torneo.Enfrentamiento e
    ) {
        boolean porEquipo = torneo.getTipo() == Torneo.Tipo.EQUIPOS;

        // participante (jugador o equipo) -> ¿todos sus resultados son victoria?
        Map<String, Boolean> victoria = new LinkedHashMap<>();
        for (Partida.Participante p : partida.getParticipantes()) {
            String clave = porEquipo ? p.getEquipoId() : p.getJugadorId();
            victoria.merge(
                    clave,
                    "VICTORIA".equalsIgnoreCase(p.getResultadoIndividual()),
                    Boolean::logicalAnd
            );
        }

        for (String participante : victoria.keySet()) {
            if (participante == null
                    || !torneo.getInscritos().contains(participante)) {
                throw new ResponseStatusException(
                        BAD_REQUEST,
                        "El participante " + participante + " de la partida "
                                + "no está inscrito en el torneo"
                );
            }
        }

        if (!victoria.keySet().equals(
                Set.of(e.getParticipanteAId(), e.getParticipanteBId()))) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "Los participantes de la partida deben ser exactamente "
                            + "los del enfrentamiento"
            );
        }

        List<String> ganadores = victoria.entrySet().stream()
                .filter(Map.Entry::getValue)
                .map(Map.Entry::getKey)
                .toList();
        boolean empate = partida.getParticipantes().stream().allMatch(
                p -> "EMPATE".equalsIgnoreCase(p.getResultadoIndividual()));
        if (empate && torneo.getFormato() == Torneo.Formato.LIGA) {
            return null;
        }
        if (ganadores.size() != 1) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "La partida debe tener exactamente un ganador "
                            + "(resultado VICTORIA)"
            );
        }
        return ganadores.get(0);
    }

    // En eliminación directa la ronda nueva se arma solo con los ganadores
    // de la anterior, y no hay ronda después de la final.
    private void validarSiguienteRonda(
            Torneo.Fase anterior, Set<String> participantes
    ) {
        if (anterior.getEnfrentamientos().size() == 1) {
            throw new ResponseStatusException(
                    CONFLICT, "La final ya fue programada: no hay más rondas"
            );
        }

        Set<String> ganadores = new HashSet<>();

        for (Torneo.Enfrentamiento e : anterior.getEnfrentamientos()) {
            if (e.getGanadorId() == null) {
                throw new ResponseStatusException(
                        CONFLICT,
                        "La fase anterior aún tiene enfrentamientos sin ganador"
                );
            }
            ganadores.add(e.getGanadorId());
        }

        if (!ganadores.equals(participantes)) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "En eliminación directa la siguiente ronda se arma con los "
                            + "ganadores de la anterior: " + ganadores
            );
        }
    }

    private Torneo.Enfrentamiento buscarEnfrentamiento(
            Torneo torneo, Integer orden, Integer numero
    ) {
        return fasesDe(torneo).stream()
                .filter(f -> f.getOrden().equals(orden))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "No existe la fase " + orden))
                .getEnfrentamientos().stream()
                .filter(e -> e.getNumero().equals(numero))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "No existe el enfrentamiento " + numero
                        + " en la fase " + orden));
    }

    private void exigirEnCurso(Torneo torneo, String accion) {
        if (torneo.getEstado() != Torneo.Estado.EN_CURSO) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "Solo se puede " + accion + " en un torneo en curso"
            );
        }
    }

    // Torneos anteriores a D-04 pueden no tener el campo `fases`
    private List<Torneo.Fase> fasesDe(Torneo torneo) {
        return torneo.getFases() == null ? List.of() : torneo.getFases();
    }

    // INSCRIPCIONES o EN_CURSO -> CANCELADO (no se puede cancelar un
    // torneo finalizado ni uno ya cancelado)
    public TorneoResponse cancelar(String id) {

        Torneo torneo = obtenerTorneo(id);

        if (torneo.getEstado() == Torneo.Estado.FINALIZADO
                || torneo.getEstado() == Torneo.Estado.CANCELADO) {
            throw new ResponseStatusException(
                    CONFLICT,
                    "No se puede cancelar un torneo " + torneo.getEstado()
            );
        }

        Query query = new Query(
                Criteria.where("id").is(id)
                        .and("estado").in(
                                Torneo.Estado.INSCRIPCIONES,
                                Torneo.Estado.EN_CURSO
                        )
        );

        if (mongoTemplate.updateFirst(
                query,
                new Update().set("estado", Torneo.Estado.CANCELADO),
                Torneo.class
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(
                    CONFLICT, "El torneo ya no se puede cancelar"
            );
        }

        return convertirRespuesta(obtenerTorneo(id));
    }

    // ---------- Clasificación (D-06, RF-48) ----------

    // Tabla de posiciones calculada desde los enfrentamientos con resultado
    // (RF-23): 3 puntos por victoria, 1 por empate. Incluye a todos los
    // inscritos. Orden: puntos y, como desempate, la diferencia (victorias
    // menos derrotas: los enfrentamientos no guardan marcador); quienes
    // igualan en ambos comparten posición (1, 2, 2, 4).
    public List<PosicionResponse> clasificacion(String id) {

        var enCache = clasificacionCache.leer(id);
        if (enCache.isPresent()) {
            return enCache.get();
        }

        List<PosicionResponse> tabla = calcularClasificacion(obtenerTorneo(id));
        clasificacionCache.guardar(id, tabla);
        return tabla;
    }

    private List<PosicionResponse> calcularClasificacion(Torneo torneo) {

        Map<String, int[]> filas = new LinkedHashMap<>(); // {jugados, ganados, empatados}
        torneo.getInscritos().forEach(p -> filas.put(p, new int[3]));

        for (Torneo.Fase fase : fasesDe(torneo)) {
            for (Torneo.Enfrentamiento e : fase.getEnfrentamientos()) {
                // Con resultado: tiene ganador o, si es empate, la partida
                if (e.getGanadorId() == null && e.getPartidaId() == null) {
                    continue;
                }
                for (String p : new String[]{
                        e.getParticipanteAId(), e.getParticipanteBId()}) {
                    int[] fila = filas.get(p);
                    if (fila != null) {
                        fila[0]++;
                        if (e.getGanadorId() == null) {
                            fila[2]++;
                        } else if (p.equals(e.getGanadorId())) {
                            fila[1]++;
                        }
                    }
                }
            }
        }

        List<PosicionResponse> ordenadas = filas.entrySet().stream()
                .map(en -> {
                    int jugados = en.getValue()[0];
                    int ganados = en.getValue()[1];
                    int empatados = en.getValue()[2];
                    int perdidos = jugados - ganados - empatados;
                    return new PosicionResponse(
                            0, en.getKey(), jugados, ganados, empatados,
                            perdidos, ganados - perdidos,
                            ganados * PUNTOS_POR_VICTORIA
                                    + empatados * PUNTOS_POR_EMPATE);
                })
                .sorted(Comparator
                        .comparingInt(PosicionResponse::puntos).reversed()
                        .thenComparing(Comparator
                                .comparingInt(PosicionResponse::diferencia)
                                .reversed())
                        .thenComparing(PosicionResponse::participanteId))
                .toList();

        List<PosicionResponse> resultado = new ArrayList<>();
        for (int i = 0; i < ordenadas.size(); i++) {
            PosicionResponse f = ordenadas.get(i);
            int posicion = i + 1;
            if (i > 0) {
                PosicionResponse previa = ordenadas.get(i - 1);
                if (previa.puntos() == f.puntos()
                        && previa.diferencia() == f.diferencia()) {
                    posicion = resultado.get(i - 1).posicion();
                }
            }
            resultado.add(new PosicionResponse(
                    posicion, f.participanteId(), f.jugados(), f.ganados(),
                    f.empatados(), f.perdidos(), f.diferencia(), f.puntos()));
        }
        return resultado;
    }

    // ---------- Auxiliares ----------

    private Torneo obtenerTorneo(String id) {
        return torneoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        NOT_FOUND, "No existe el torneo con ID: " + id
                ));
    }

    // Filtro: torneo con ese id que está en el estado indicado
    private Query conEstado(String id, Torneo.Estado estado) {
        return new Query(
                Criteria.where("id").is(id).and("estado").is(estado)
        );
    }

    // Filtro: torneo con ese id que sigue abierto a inscripciones
    private Query enInscripciones(String id) {
        return conEstado(id, Torneo.Estado.INSCRIPCIONES);
    }

    private void validar(TorneoRequest request) {

        if (request.getFechaFin().isBefore(request.getFechaInicio())) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "La fecha de fin no puede ser anterior a la de inicio"
            );
        }

        Videojuego videojuego = videojuegoRepository
                .findById(request.getVideojuegoId())
                .orElseThrow(() -> new ResponseStatusException(
                        BAD_REQUEST, "El videojuego no existe"
                ));

        if (!Boolean.TRUE.equals(videojuego.getActivo())) {
            throw new ResponseStatusException(
                    BAD_REQUEST, "El videojuego está desactivado"
            );
        }

        Temporada temporada = temporadaRepository
                .findById(request.getTemporadaId())
                .orElseThrow(() -> new ResponseStatusException(
                        BAD_REQUEST, "La temporada no existe"
                ));

        if (request.getFechaInicio().isBefore(temporada.getFechaInicio())
                || request.getFechaFin().isAfter(temporada.getFechaFin())) {
            throw new ResponseStatusException(
                    BAD_REQUEST,
                    "Las fechas del torneo deben estar dentro de la temporada ("
                            + temporada.getFechaInicio() + " a "
                            + temporada.getFechaFin() + ")"
            );
        }
    }

    private TorneoResponse convertirRespuesta(Torneo torneo) {
        return new TorneoResponse(
                torneo.getId(),
                torneo.getNombre(),
                torneo.getVideojuegoId(),
                torneo.getTemporadaId(),
                torneo.getEstado(),
                torneo.getFechaInicio(),
                torneo.getFechaFin(),
                torneo.getFormato(),
                torneo.getTipo(),
                torneo.getInscritos(),
                torneo.getGanadorId(),
                fasesDe(torneo)
        );
    }
}
