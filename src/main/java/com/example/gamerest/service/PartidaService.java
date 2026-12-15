
package com.example.gamerest.service;

import com.example.gamerest.dto.PartidaRequest;
import com.example.gamerest.dto.PartidaResponse;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.PartidaRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import com.example.gamerest.repository.EquipoRepository;
import com.example.gamerest.entity.Equipo;
import com.example.gamerest.entity.Torneo;
import com.example.gamerest.repository.TorneoRepository;
import java.util.HashSet;
import java.util.Set;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import com.example.gamerest.entity.Temporada;
import com.example.gamerest.repository.TemporadaRepository;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;

@Service
public class PartidaService {

    private final PartidaRepository partidaRepository;
    private final VideojuegoRepository videojuegoRepository;
    private final JugadorRepository jugadorRepository;
    private final TemporadaRepository temporadaRepository;
    private final EquipoRepository equipoRepository;
    private final TorneoRepository torneoRepository;
    private final JugadorService jugadorService;
    private final EstadisticaTemporadaService estadisticaTemporadaService;
    private final TorneoService torneoService;
    private final EquipoService equipoService;

    public PartidaService(
            PartidaRepository partidaRepository,
            VideojuegoRepository videojuegoRepository,
            JugadorRepository jugadorRepository,
            TemporadaRepository temporadaRepository,
            EquipoRepository equipoRepository,
            TorneoRepository torneoRepository,
            JugadorService jugadorService,
            EstadisticaTemporadaService estadisticaTemporadaService,
            TorneoService torneoService,
            EquipoService equipoService
    ) {
        this.partidaRepository = partidaRepository;
        this.videojuegoRepository = videojuegoRepository;
        this.jugadorRepository = jugadorRepository;
        this.temporadaRepository = temporadaRepository;
        this.equipoRepository = equipoRepository;
        this.torneoRepository = torneoRepository;
        this.jugadorService = jugadorService;
        this.estadisticaTemporadaService = estadisticaTemporadaService;
        this.torneoService = torneoService;
        this.equipoService = equipoService;
    }


    private void validarTorneo(
            String torneoId,
            String videojuegoId,
            String temporadaId,
            List<PartidaRequest.ParticipanteRequest> participantes
    ) {

        // Si la partida no pertenece a un torneo, no hay validación
        if (torneoId == null || torneoId.isBlank()) {
            return;
        }

        Torneo torneo = torneoRepository.findById(torneoId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe el torneo con ID: " + torneoId
                ));

        // Validar estado
        if (torneo.getEstado() != Torneo.Estado.EN_CURSO) {
            throw new IllegalArgumentException(
                    "El torneo no está en curso"
            );
        }

        // Validar videojuego
        if (!torneo.getVideojuegoId().equals(videojuegoId)) {
            throw new IllegalArgumentException(
                    "El torneo pertenece a otro videojuego"
            );
        }

        // Validar temporada
        if (torneo.getTemporadaId() == null
                || !torneo.getTemporadaId().equals(temporadaId)) {
            throw new IllegalArgumentException(
                    "La temporada de la partida no coincide con la del torneo"
            );
        }

        // Validar inscripciones según el tipo de torneo
        for (PartidaRequest.ParticipanteRequest participante : participantes) {

            if (torneo.getTipo() == Torneo.Tipo.INDIVIDUAL) {

                if (participante.equipoId() != null
                        && !participante.equipoId().isBlank()) {
                    throw new IllegalArgumentException(
                            "Un torneo individual no admite participantes por equipo"
                    );
                }

                if (!torneo.getInscritos().contains(participante.jugadorId())) {
                    throw new IllegalArgumentException(
                            "El jugador no está inscrito en el torneo: "
                                    + participante.jugadorId()
                    );
                }

            } else if (torneo.getTipo() == Torneo.Tipo.EQUIPOS) {

                String equipoId = participante.equipoId();

                if (equipoId == null || equipoId.isBlank()) {
                    throw new IllegalArgumentException(
                            "El participante debe indicar un equipo para este torneo"
                    );
                }

                if (!torneo.getInscritos().contains(equipoId)) {
                    throw new IllegalArgumentException(
                            "El equipo no está inscrito en el torneo: " + equipoId
                    );
                }
            }
        }
    }

    private void validarParticipantes(
            PartidaRequest request
    ) {

        if (request.participantes() == null
                || request.participantes().size() < 2) {
            throw new IllegalArgumentException(
                    "Una partida debe tener al menos dos participantes"
            );
        }

        Set<String> jugadoresRegistrados = new HashSet<>();

        for (PartidaRequest.ParticipanteRequest participante
                : request.participantes()) {

            if (!jugadoresRegistrados.add(participante.jugadorId())) {
                throw new IllegalArgumentException(
                        "El jugador aparece más de una vez en la partida: "
                                + participante.jugadorId()
                );
            }
        }
    }



    private void validarEquipoParticipante(
            String equipoId,
            String jugadorId
    ) {

        // Si el participante no tiene equipo, no se valida pertenencia
        if (equipoId == null || equipoId.isBlank()) {
            return;
        }

        Equipo equipo = equipoRepository.findById(equipoId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe el equipo con ID: " + equipoId
                ));

        boolean perteneceAlEquipo = equipo.getMiembros() != null
                && equipo.getMiembros().stream()
                .anyMatch(miembro ->
                        miembro.getJugadorId().equals(jugadorId)
                                && miembro.getFechaSalida() == null
                );

        if (!perteneceAlEquipo) {
            throw new IllegalArgumentException(
                    "El jugador " + jugadorId
                            + " no es miembro activo del equipo " + equipoId
            );
        }
    }



    private void validarMetricas(
            Videojuego videojuego,
            PartidaRequest.ParticipanteRequest participante
    ) {

        Map<String, Object> metricas = participante.metricas();

        if (videojuego.getMetricasPartida() == null) {
            if (metricas != null && !metricas.isEmpty()) {
                throw new IllegalArgumentException(
                        "Este videojuego no tiene métricas configuradas"
                );
            }
            return;
        }

        Set<String> nombresPermitidos = new HashSet<>();

        for (Videojuego.MetricaPartida definicion
                : videojuego.getMetricasPartida()) {

            String nombre = definicion.getNombre();
            nombresPermitidos.add(nombre);

            Object valor = metricas == null ? null : metricas.get(nombre);

            // Validar métricas obligatorias
            if (Boolean.TRUE.equals(definicion.getObligatoria())
                    && valor == null) {
                throw new IllegalArgumentException(
                        "Falta la métrica obligatoria: " + nombre
                );
            }

            if (valor == null) {
                continue;
            }

            switch (definicion.getTipo()) {

                case NUMERO:
                    if (!(valor instanceof Number)) {
                        throw new IllegalArgumentException(
                                nombre + " debe ser un número"
                        );
                    }
                    break;

                case TEXTO:
                    if (!(valor instanceof String)) {
                        throw new IllegalArgumentException(
                                nombre + " debe ser texto"
                        );
                    }
                    break;

                case TIEMPO:
                    if (!(valor instanceof String)) {
                        throw new IllegalArgumentException(
                                nombre + " debe estar en formato HH:mm:ss"
                        );
                    }

                    try {
                        DateTimeFormatter formato =
                                DateTimeFormatter.ofPattern("HH:mm:ss")
                                        .withResolverStyle(
                                                java.time.format.ResolverStyle.STRICT
                                        );

                        LocalTime.parse((String) valor, formato);

                    } catch (DateTimeParseException e) {
                        throw new IllegalArgumentException(
                                nombre + " debe tener formato HH:mm:ss"
                        );
                    }
                    break;

                case PORCENTAJE:
                    if (!(valor instanceof Number)) {
                        throw new IllegalArgumentException(
                                nombre + " debe ser un porcentaje numérico"
                        );
                    }

                    double porcentaje = ((Number) valor).doubleValue();

                    if (porcentaje < 0 || porcentaje > 100) {
                        throw new IllegalArgumentException(
                                nombre + " debe estar entre 0 y 100"
                        );
                    }
                    break;
            }
        }

        // Rechazar métricas no definidas en el videojuego
        if (metricas != null) {
            for (String nombreEnviado : metricas.keySet()) {
                if (!nombresPermitidos.contains(nombreEnviado)) {
                    throw new IllegalArgumentException(
                            "Métrica no permitida para este videojuego: "
                                    + nombreEnviado
                    );
                }
            }
        }
    }




    // Registrar una partida
    public PartidaResponse crearPartida(PartidaRequest request) {

        // Validar que el videojuego exista
        Videojuego videojuego = videojuegoRepository
                .findById(request.videojuegoId())
                .orElseThrow(() ->
                        new IllegalArgumentException("El videojuego no existe"));

        // Validar que el modo corresponda al videojuego
        if (videojuego.getModos() != null
                && !videojuego.getModos().isEmpty()) {

            boolean modoValido = videojuego.getModos().stream()
                    .anyMatch(modo ->
                            modo.equalsIgnoreCase(request.modo()));

            if (!modoValido) {
                throw new IllegalArgumentException(
                        "El modo no está permitido para este videojuego");
            }
        }
// Validar jugadores, equipos y métricas
        for (PartidaRequest.ParticipanteRequest participante
                : request.participantes()) {

            // Validar que el jugador exista
            boolean existeJugador = jugadorRepository
                    .existsById(participante.jugadorId());

            if (!existeJugador) {
                throw new IllegalArgumentException(
                        "No existe el jugador con ID: "
                                + participante.jugadorId());
            }

            // Validar que pertenezca al equipo indicado
            validarEquipoParticipante(
                    participante.equipoId(),
                    participante.jugadorId()
            );

            // Validar métricas individuales
            validarMetricas(videojuego, participante);
        }
        // Validar estructura de participantes
        validarParticipantes(request);
        // Validar resultados individuales
        validarResultados(request);
        // Validar coherencia entre resultado general e individuales
        validarCoherenciaResultados(request);


        // Construir la partida
        Partida partida = new Partida();

        partida.setVideojuegoId(request.videojuegoId());
        // Validar y asignar la temporada correspondiente
        String temporadaValidadaId = validarTemporada(
                request.temporadaId(),
                request.fecha()
        );
        partida.setTemporadaId(temporadaValidadaId);
        // Validar el torneo antes de asociarlo a la partida
// Validar torneo, temporada, videojuego e inscripciones
        validarTorneo(
                request.torneoId(),
                request.videojuegoId(),
                temporadaValidadaId,
                request.participantes()
        );
        partida.setTorneoId(request.torneoId());
        partida.setFecha(request.fecha());
        partida.setDuracionMinutos(request.duracionMinutos());
        partida.setModo(request.modo());
        partida.setMapa(request.mapa());
        partida.setResultado(request.resultado());
        partida.setEstado(request.estado());

        // Registrar participantes
        List<Partida.Participante> participantes =
                request.participantes().stream()
                        .map(datos -> {
                            Partida.Participante participante =
                                    new Partida.Participante();

                            participante.setJugadorId(datos.jugadorId());
                            participante.setEquipoId(datos.equipoId());
                            participante.setPersonaje(datos.personaje());
                            participante.setResultadoIndividual(
                                    datos.resultadoIndividual());
                            participante.setMetricas(datos.metricas());

                            return participante;
                        })
                        .toList();

        partida.setParticipantes(participantes);

        // Guardar en MongoDB
        Partida partidaGuardada = partidaRepository.save(partida);

        // RF-13: solo una partida finalizada afecta las estadísticas
        // (y, por ellas, los logros). EN_CURSO y CANCELADA no.
        if (partidaGuardada.getEstado() == Partida.EstadoPartida.FINALIZADA) {
            double horas = partidaGuardada.getDuracionMinutos() == null
                    ? 0 : partidaGuardada.getDuracionMinutos() / 60.0;
            for (Partida.Participante p : partidaGuardada.getParticipantes()) {
                jugadorService.actualizarEstadisticasPartida(
                        p.getJugadorId(), p.getResultadoIndividual(), horas);

                // RF-27: el puntaje de habilidad ya incluye esta partida
                Double puntaje = jugadorRepository.findById(p.getJugadorId())
                        .map(j -> j.getEstadisticas().getPuntajeHabilidad())
                        .orElse(null);
                estadisticaTemporadaService.registrarResultadoPartida(
                        partidaGuardada.getTemporadaId(), p.getJugadorId(),
                        partidaGuardada.getVideojuegoId(),
                        p.getResultadoIndividual(), puntaje, p.getMetricas());
            }

            // RF-15: estadísticas de cada equipo que jugó, una vez por partida
            Map<String, List<String>> resultadosPorEquipo = new java.util.LinkedHashMap<>();
            for (Partida.Participante p : partidaGuardada.getParticipantes()) {
                if (p.getEquipoId() != null) {
                    resultadosPorEquipo
                            .computeIfAbsent(p.getEquipoId(), k -> new java.util.ArrayList<>())
                            .add(p.getResultadoIndividual());
                }
            }
            resultadosPorEquipo.forEach((equipoId, resultados) -> equipoService.registrarPartida(
                    equipoId,
                    resultados.stream().anyMatch("VICTORIA"::equalsIgnoreCase),
                    resultados.stream().anyMatch("DERROTA"::equalsIgnoreCase)));

            // D-05: si es de un torneo, decide el enfrentamiento que le toca
            if (partidaGuardada.getTorneoId() != null) {
                try {
                    torneoService.asociarPartidaSiCorresponde(partidaGuardada);
                } catch (RuntimeException e) {
                    // La partida ya está guardada: un fallo aquí no la invalida
                    // y puede asociarse a mano desde el torneo.
                    LoggerFactory.getLogger(PartidaService.class).warn(
                            "No se pudo asociar la partida {} al torneo: {}",
                            partidaGuardada.getId(), e.toString());
                }
            }
        }

        return convertirResponse(partidaGuardada);
    }

    private String validarTemporada(String temporadaId, LocalDateTime fecha) {

        LocalDate fechaPartida = fecha.toLocalDate();

        // Si se proporciona un ID, buscar esa temporada
        if (temporadaId != null && !temporadaId.isBlank()) {

            Temporada temporada = temporadaRepository.findById(temporadaId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "La temporada indicada no existe"
                    ));

            if (temporada.getEstado() != Temporada.EstadoTemporada.ACTIVA) {
                throw new IllegalArgumentException(
                        "La temporada no está activa"
                );
            }

            if (fechaPartida.isBefore(temporada.getFechaInicio())
                    || fechaPartida.isAfter(temporada.getFechaFin())) {
                throw new IllegalArgumentException(
                        "La fecha de la partida está fuera del periodo de la temporada"
                );
            }

            return temporada.getId();
        }

        // Si no se proporciona ID, buscar temporada por fecha
        List<Temporada> temporadas = temporadaRepository
                .findByFechaInicioLessThanEqualAndFechaFinGreaterThanEqual(
                        fechaPartida,
                        fechaPartida
                );

        return temporadas.stream()
                .filter(t -> t.getEstado() == Temporada.EstadoTemporada.ACTIVA)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe una temporada activa para la fecha de la partida"
                ))
                .getId();
    }

    private void validarResultados(
            PartidaRequest request
    ) {

        for (PartidaRequest.ParticipanteRequest participante
                : request.participantes()) {

            String resultado = participante.resultadoIndividual();

            if (resultado == null || resultado.isBlank()) {
                throw new IllegalArgumentException(
                        "Cada participante debe tener un resultado individual"
                );
            }

            if (!resultado.equalsIgnoreCase("VICTORIA")
                    && !resultado.equalsIgnoreCase("DERROTA")
                    && !resultado.equalsIgnoreCase("EMPATE")) {
                throw new IllegalArgumentException(
                        "Resultado individual inválido para el jugador: "
                                + participante.jugadorId()
                );
            }
        }
    }

    private void validarCoherenciaResultados(PartidaRequest request) {

        String resultadoGeneral = request.resultado();

        if (resultadoGeneral == null || resultadoGeneral.isBlank()) {
            throw new IllegalArgumentException(
                    "El resultado general de la partida es obligatorio"
            );
        }

        long victorias = request.participantes().stream()
                .filter(p -> "VICTORIA".equalsIgnoreCase(
                        p.resultadoIndividual()))
                .count();

        long derrotas = request.participantes().stream()
                .filter(p -> "DERROTA".equalsIgnoreCase(
                        p.resultadoIndividual()))
                .count();

        long empates = request.participantes().stream()
                .filter(p -> "EMPATE".equalsIgnoreCase(
                        p.resultadoIndividual()))
                .count();

        if (resultadoGeneral.equalsIgnoreCase("VICTORIA")) {

            if (victorias == 0 || derrotas == 0) {
                throw new IllegalArgumentException(
                        "Una partida con victoria debe tener ganadores y perdedores"
                );
            }

        } else if (resultadoGeneral.equalsIgnoreCase("EMPATE")) {

            if (empates != request.participantes().size()) {
                throw new IllegalArgumentException(
                        "Todos los participantes deben tener EMPATE"
                );
            }

        } else {

            throw new IllegalArgumentException(
                    "El resultado general debe ser VICTORIA o EMPATE"
            );
        }
    }

    // Consultar historial de partidas de un jugador
    public Page<PartidaResponse> historialJugador(
            String jugadorId,
            int pagina,
            int tamano
    ) {

        // Validar que el jugador exista
        if (!jugadorRepository.existsById(jugadorId)) {
            throw new ResponseStatusException(NOT_FOUND,
                    "No existe el jugador con ID: " + jugadorId
            );
        }

        // Validar los parámetros de paginación
        if (pagina < 0 || tamano <= 0) {
            throw new IllegalArgumentException(
                    "La página debe ser mayor o igual a cero "
                            + "y el tamaño debe ser mayor que cero"
            );
        }

        Pageable pageable = PageRequest.of(pagina, tamano);

        Page<Partida> partidas = partidaRepository
                .findByParticipantesJugadorIdOrderByFechaDesc(
                        jugadorId,
                        pageable
                );

        return partidas.map(this::convertirResponse);
    }

    public Page<PartidaResponse> historialJugadorPorVideojuego(
            String jugadorId,
            String videojuegoId,
            int pagina,
            int tamano
    ) {
        // Validar que el jugador exista
        jugadorRepository.findById(jugadorId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No existe el jugador con ID: " + jugadorId
                ));

        // Validar que el videojuego exista
        videojuegoRepository.findById(videojuegoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No existe el videojuego con ID: " + videojuegoId
                ));

        // Validar paginación
        if (pagina < 0 || tamano <= 0) {
            throw new IllegalArgumentException(
                    "La página debe ser mayor o igual a cero y el tamaño debe ser positivo"
            );
        }

        Pageable pageable = PageRequest.of(pagina, tamano);

        // Consultar partidas del jugador en ese videojuego
        Page<Partida> partidas = partidaRepository
                .findByParticipantesJugadorIdAndVideojuegoIdOrderByFechaDesc(
                        jugadorId,
                        videojuegoId,
                        pageable
                );

        return partidas.map(this::convertirResponse);
    }
    public Page<PartidaResponse> historialEquipo(
            String equipoId,
            int pagina,
            int tamano
    ) {
        // Validar que el equipo exista
        equipoRepository.findById(equipoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No existe el equipo con ID: " + equipoId
                ));

        // Validar paginación
        if (pagina < 0 || tamano <= 0) {
            throw new IllegalArgumentException(
                    "La página debe ser mayor o igual a cero y el tamaño debe ser positivo"
            );
        }

        Pageable pageable = PageRequest.of(pagina, tamano);

        // Consultar partidas del equipo
        Page<Partida> partidas = partidaRepository
                .findByParticipantesEquipoIdOrderByFechaDesc(
                        equipoId,
                        pageable
                );

        return partidas.map(this::convertirResponse);
    }
    public Page<PartidaResponse> historialEquipoPorVideojuego(
            String equipoId,
            String videojuegoId,
            int pagina,
            int tamano
    ) {
        // Validar que el equipo exista
        equipoRepository.findById(equipoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No existe el equipo con ID: " + equipoId
                ));

        // Validar que el videojuego exista
        videojuegoRepository.findById(videojuegoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No existe el videojuego con ID: " + videojuegoId
                ));

        // Validar paginación
        if (pagina < 0 || tamano <= 0) {
            throw new IllegalArgumentException(
                    "La página debe ser mayor o igual a cero y el tamaño debe ser positivo"
            );
        }

        Pageable pageable = PageRequest.of(pagina, tamano);

        // Consultar partidas del equipo en ese videojuego
        Page<Partida> partidas = partidaRepository
                .findByParticipantesEquipoIdAndVideojuegoIdOrderByFechaDesc(
                        equipoId,
                        videojuegoId,
                        pageable
                );

        return partidas.map(this::convertirResponse);
    }
    public Page<PartidaResponse> historialVideojuego(
            String videojuegoId,
            int pagina,
            int tamano
    ) {
        // Validar que el videojuego exista
        videojuegoRepository.findById(videojuegoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No existe el videojuego con ID: " + videojuegoId
                ));

        // Validar paginación
        if (pagina < 0 || tamano <= 0) {
            throw new IllegalArgumentException(
                    "La página debe ser mayor o igual a cero y el tamaño debe ser positivo"
            );
        }

        Pageable pageable = PageRequest.of(pagina, tamano);

        // Consultar partidas del videojuego
        Page<Partida> partidas = partidaRepository
                .findByVideojuegoIdOrderByFechaDesc(
                        videojuegoId,
                        pageable
                );

        return partidas.map(this::convertirResponse);
    }





    // Convertir entidad a DTO de respuesta
    private PartidaResponse convertirResponse(Partida partida) {

        List<PartidaResponse.ParticipanteResponse> participantes =
                partida.getParticipantes().stream()
                        .map(p -> new PartidaResponse.ParticipanteResponse(
                                p.getJugadorId(),
                                p.getEquipoId(),
                                p.getPersonaje(),
                                p.getResultadoIndividual(),
                                p.getMetricas()
                        ))
                        .toList();

        return new PartidaResponse(
                partida.getId(),
                partida.getVideojuegoId(),
                partida.getTemporadaId(),
                partida.getTorneoId(),
                partida.getFecha(),
                partida.getDuracionMinutos(),
                partida.getModo(),
                partida.getMapa(),
                partida.getResultado(),
                partida.getEstado(),
                participantes
        );
    }
}
