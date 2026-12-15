package com.example.gamerest.service;

import com.example.gamerest.dto.PartidaResponse;
import com.example.gamerest.dto.ReporteResponse;
import com.example.gamerest.dto.ReporteResponse.EstadisticaGenero;
import com.example.gamerest.dto.ReporteResponse.Evolucion;
import com.example.gamerest.dto.ReporteResponse.EvolucionTemporada;
import com.example.gamerest.dto.ReporteResponse.GrupoJugadores;
import com.example.gamerest.dto.ReporteResponse.JuegoPopular;
import com.example.gamerest.dto.ReporteResponse.MejorEquipo;
import com.example.gamerest.dto.ReporteResponse.Pagina;
import com.example.gamerest.dto.ReporteResponse.RendimientoTemporada;
import com.example.gamerest.dto.ReporteResponse.TopVictorias;
import com.example.gamerest.entity.Equipo;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.entity.Partida;
import com.example.gamerest.entity.Temporada;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.repository.EquipoRepository;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.TemporadaRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

// J-07 a J-15 / RF-41 a RF-49: reportes con agregaciones de MongoDB.
// Todos se calculan desde la colección partidas (solo FINALIZADA), que es la
// fuente de verdad, salvo el clasificador (RF-49), que lee jugadores.
// Las tuberías usan los nombres de campo guardados (snake_case, ObjectId),
// así se pueden copiar a Compass para comprobar los resultados.
// Cada reporte pasa por la caché de Redis (J-06) con las colecciones que lee.
@Service
public class ReporteService {

    private static final String FINALIZADA = Partida.EstadoPartida.FINALIZADA.name();

    private final MongoTemplate mongoTemplate;
    private final ReporteCache cache;
    private final JugadorRepository jugadorRepository;
    private final VideojuegoRepository videojuegoRepository;
    private final TemporadaRepository temporadaRepository;
    private final EquipoRepository equipoRepository;

    public ReporteService(
            MongoTemplate mongoTemplate,
            ReporteCache cache,
            JugadorRepository jugadorRepository,
            VideojuegoRepository videojuegoRepository,
            TemporadaRepository temporadaRepository,
            EquipoRepository equipoRepository
    ) {
        this.mongoTemplate = mongoTemplate;
        this.cache = cache;
        this.jugadorRepository = jugadorRepository;
        this.videojuegoRepository = videojuegoRepository;
        this.temporadaRepository = temporadaRepository;
        this.equipoRepository = equipoRepository;
    }

    // ---------------------------------------------------------------- RF-41

    public ReporteCache.Resultado<List<TopVictorias>> topVictorias(int limite, String videojuegoId, String temporadaId) {
        validarLimite(limite);
        return cache.obtener("top-victorias",
                parametros("limite", limite, "videojuego", videojuegoId, "temporada", temporadaId),
                Set.of("partidas", "jugadores"),
                new TypeReference<>() { },
                () -> calcularTopVictorias(limite, videojuegoId, temporadaId));
    }

    private List<TopVictorias> calcularTopVictorias(int limite, String videojuegoId, String temporadaId) {
        List<Document> filas = agregar("partidas", List.of(
                filtroPartidas(videojuegoId, temporadaId),
                new Document("$unwind", "$participantes"),
                new Document("$group", new Document("_id", "$participantes.jugador_id")
                        .append("partidas", new Document("$sum", 1))
                        .append("victorias", contar("VICTORIA"))
                        .append("empates", contar("EMPATE"))
                        .append("derrotas", contar("DERROTA"))),
                new Document("$sort", new Document("victorias", -1).append("partidas", 1).append("_id", 1)),
                new Document("$limit", limite)
        ));

        Map<String, Jugador> jugadores = porId(jugadorRepository.findAllById(ids(filas)), Jugador::getId);
        List<TopVictorias> respuesta = new ArrayList<>();
        for (Document fila : filas) {
            String id = id(fila);
            Jugador jugador = jugadores.get(id);
            long partidas = entero(fila, "partidas");
            long victorias = entero(fila, "victorias");
            respuesta.add(new TopVictorias(respuesta.size() + 1, id,
                    jugador == null ? null : jugador.getAlias(),
                    jugador == null ? null : jugador.getPais(),
                    partidas, victorias, entero(fila, "empates"), entero(fila, "derrotas"),
                    porcentaje(victorias, partidas)));
        }
        return respuesta;
    }

    // ---------------------------------------------------------------- RF-42

    public ReporteCache.Resultado<List<JuegoPopular>> juegosPopulares(int limite, String temporadaId) {
        validarLimite(limite);
        return cache.obtener("juegos-populares",
                parametros("limite", limite, "temporada", temporadaId),
                Set.of("partidas", "videojuegos"),
                new TypeReference<>() { },
                () -> calcularJuegosPopulares(limite, temporadaId));
    }

    private List<JuegoPopular> calcularJuegosPopulares(int limite, String temporadaId) {
        List<Document> filas = agregar("partidas", List.of(
                filtroPartidas(null, temporadaId),
                new Document("$project", new Document("videojuego_id", 1)
                        .append("duracion_min", 1)
                        .append("jugadores", "$participantes.jugador_id")),
                new Document("$group", new Document("_id", "$videojuego_id")
                        .append("partidas", new Document("$sum", 1))
                        // horas-jugador: cada participante juega toda la partida
                        .append("minutos", new Document("$sum", new Document("$multiply", List.of(
                                new Document("$ifNull", List.of("$duracion_min", 0)),
                                new Document("$size", "$jugadores")))))
                        .append("listas", new Document("$push", "$jugadores"))),
                new Document("$project", new Document("partidas", 1)
                        .append("minutos", 1)
                        .append("jugadoresUnicos", new Document("$size", unionDeListas("$listas")))),
                new Document("$sort", new Document("partidas", -1)
                        .append("jugadoresUnicos", -1).append("minutos", -1).append("_id", 1)),
                new Document("$limit", limite)
        ));

        Map<String, Videojuego> juegos = porId(videojuegoRepository.findAllById(ids(filas)), Videojuego::getId);
        List<JuegoPopular> respuesta = new ArrayList<>();
        for (Document fila : filas) {
            String id = id(fila);
            Videojuego juego = juegos.get(id);
            respuesta.add(new JuegoPopular(respuesta.size() + 1, id,
                    juego == null ? null : juego.getTitulo(),
                    juego == null ? null : juego.getGenero(),
                    entero(fila, "partidas"), entero(fila, "jugadoresUnicos"),
                    redondear(decimal(fila, "minutos") / 60.0)));
        }
        return respuesta;
    }

    // ---------------------------------------------------------------- RF-43

    public ReporteCache.Resultado<List<RendimientoTemporada>> rendimientoTemporada(
            String temporadaId, String tipo, String videojuegoId) {
        String tipoNormalizado = tipo == null ? "jugador" : tipo.toLowerCase();
        if (!tipoNormalizado.equals("jugador") && !tipoNormalizado.equals("equipo")) {
            throw new IllegalArgumentException("El tipo debe ser jugador o equipo");
        }
        return cache.obtener("rendimiento-temporada",
                parametros("temporada", temporadaId, "tipo", tipoNormalizado, "videojuego", videojuegoId),
                Set.of("partidas", "temporadas"),
                new TypeReference<>() { },
                () -> calcularRendimientoTemporada(temporadaId, tipoNormalizado, videojuegoId));
    }

    private List<RendimientoTemporada> calcularRendimientoTemporada(
            String temporadaId, String tipo, String videojuegoId) {
        boolean equipos = tipo.equals("equipo");
        List<Document> base = new ArrayList<>(List.of(
                filtroPartidas(videojuegoId, temporadaId),
                new Document("$unwind", "$participantes")));
        if (equipos) {
            base.add(new Document("$match", new Document("participantes.equipo_id", new Document("$ne", null))));
        }

        List<Document> totales = new ArrayList<>(base);
        if (equipos) {
            // Un equipo gana la partida si alguno de sus miembros tiene VICTORIA
            totales.add(new Document("$group", new Document("_id", new Document("partida", "$_id")
                    .append("participante", "$participantes.equipo_id")
                    .append("temporada", "$temporada_id"))
                    .append("victoria", new Document("$max", esResultado("VICTORIA")))));
            totales.add(new Document("$group", new Document("_id", "$_id.temporada")
                    .append("partidas", new Document("$sum", 1))
                    .append("victorias", new Document("$sum", "$victoria"))
                    .append("participantes", new Document("$addToSet", "$_id.participante"))));
        } else {
            totales.add(new Document("$group", new Document("_id", "$temporada_id")
                    .append("partidas", new Document("$sum", 1))
                    .append("victorias", contar("VICTORIA"))
                    .append("participantes", new Document("$addToSet", "$participantes.jugador_id"))));
        }
        List<Document> filas = agregar("partidas", totales);

        Map<String, Map<String, Double>> metricas = metricasPromedio(base, "$temporada_id");
        Map<String, Temporada> temporadas = porId(temporadaRepository.findAllById(ids(filas)), Temporada::getId);

        List<RendimientoTemporada> respuesta = new ArrayList<>();
        for (Document fila : filas) {
            String id = id(fila);
            Temporada t = temporadas.get(id);
            long partidas = entero(fila, "partidas");
            long victorias = entero(fila, "victorias");
            respuesta.add(new RendimientoTemporada(id,
                    t == null ? null : t.getNombre(),
                    t == null ? null : t.getFechaInicio(),
                    t == null ? null : t.getFechaFin(),
                    tipo,
                    fila.getList("participantes", Object.class).size(),
                    partidas, victorias, porcentaje(victorias, partidas),
                    metricas.getOrDefault(id, Map.of())));
        }
        respuesta.sort(Comparator.comparing(RendimientoTemporada::fechaInicio,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return respuesta;
    }

    // ---------------------------------------------------------------- RF-44

    public ReporteCache.Resultado<List<MejorEquipo>> mejoresEquipos(int limite, String videojuegoId, String temporadaId) {
        validarLimite(limite);
        return cache.obtener("mejores-equipos",
                parametros("limite", limite, "videojuego", videojuegoId, "temporada", temporadaId),
                Set.of("partidas", "equipos", "torneos"),
                new TypeReference<>() { },
                () -> calcularMejoresEquipos(limite, videojuegoId, temporadaId));
    }

    private List<MejorEquipo> calcularMejoresEquipos(int limite, String videojuegoId, String temporadaId) {
        // Resultado de cada equipo en cada partida: gana si un miembro gana,
        // pierde si un miembro pierde y nadie gana; si no, empata
        List<Document> filas = agregar("partidas", List.of(
                filtroPartidas(videojuegoId, temporadaId),
                new Document("$unwind", "$participantes"),
                new Document("$match", new Document("participantes.equipo_id", new Document("$ne", null))),
                new Document("$group", new Document("_id", new Document("partida", "$_id")
                        .append("equipo", "$participantes.equipo_id"))
                        .append("victoria", new Document("$max", esResultado("VICTORIA")))
                        .append("derrota", new Document("$max", esResultado("DERROTA")))),
                new Document("$group", new Document("_id", "$_id.equipo")
                        .append("partidas", new Document("$sum", 1))
                        .append("victorias", new Document("$sum", "$victoria"))
                        .append("derrotas", new Document("$sum", new Document("$cond", List.of(
                                new Document("$and", List.of(
                                        new Document("$eq", List.of("$victoria", 0)),
                                        new Document("$eq", List.of("$derrota", 1)))),
                                1, 0)))))
        ));

        Document filtroTorneos = new Document("estado", "FINALIZADO").append("ganador_id", new Document("$ne", null));
        if (videojuegoId != null) {
            filtroTorneos.append("videojuego_id", oid(videojuegoId, "videojuego"));
        }
        if (temporadaId != null) {
            filtroTorneos.append("temporada_id", oid(temporadaId, "temporada"));
        }
        Map<String, Long> torneos = new HashMap<>();
        for (Document fila : agregar("torneos", List.of(
                new Document("$match", filtroTorneos),
                new Document("$group", new Document("_id", "$ganador_id").append("ganados", new Document("$sum", 1)))))) {
            torneos.put(id(fila), entero(fila, "ganados"));
        }

        Map<String, Document> porEquipo = new HashMap<>();
        filas.forEach(f -> porEquipo.put(id(f), f));
        Set<String> candidatos = new HashSet<>(porEquipo.keySet());
        candidatos.addAll(torneos.keySet());
        // Solo equipos que existen (un torneo individual tiene a un jugador como ganador)
        Map<String, Equipo> equipos = porId(equipoRepository.findAllById(candidatos), Equipo::getId);

        List<MejorEquipo> lista = new ArrayList<>();
        for (Equipo equipo : equipos.values()) {
            Document fila = porEquipo.get(equipo.getId());
            long partidas = fila == null ? 0 : entero(fila, "partidas");
            long victorias = fila == null ? 0 : entero(fila, "victorias");
            lista.add(new MejorEquipo(0, equipo.getId(), equipo.getNombre(), equipo.getTag(),
                    partidas, victorias, fila == null ? 0 : entero(fila, "derrotas"),
                    torneos.getOrDefault(equipo.getId(), 0L), porcentaje(victorias, partidas)));
        }
        lista.sort(Comparator.comparingLong(MejorEquipo::victorias).reversed()
                .thenComparing(Comparator.comparingLong(MejorEquipo::torneosGanados).reversed())
                .thenComparing(Comparator.comparingDouble(MejorEquipo::efectividad).reversed())
                .thenComparing(MejorEquipo::equipoId));

        List<MejorEquipo> respuesta = new ArrayList<>();
        for (MejorEquipo e : lista.subList(0, Math.min(limite, lista.size()))) {
            respuesta.add(new MejorEquipo(respuesta.size() + 1, e.equipoId(), e.nombre(), e.tag(),
                    e.partidas(), e.victorias(), e.derrotas(), e.torneosGanados(), e.efectividad()));
        }
        return respuesta;
    }

    // ---------------------------------------------------------------- RF-45

    public ReporteCache.Resultado<List<EstadisticaGenero>> estadisticasGenero(String temporadaId) {
        return cache.obtener("estadisticas-genero",
                parametros("temporada", temporadaId),
                Set.of("partidas", "videojuegos"),
                new TypeReference<>() { },
                () -> calcularEstadisticasGenero(temporadaId));
    }

    private List<EstadisticaGenero> calcularEstadisticasGenero(String temporadaId) {
        List<Document> filas = agregar("partidas", List.of(
                filtroPartidas(null, temporadaId),
                new Document("$lookup", new Document("from", "videojuegos")
                        .append("localField", "videojuego_id")
                        .append("foreignField", "_id")
                        .append("as", "videojuego")),
                new Document("$unwind", "$videojuego"),
                new Document("$group", new Document("_id", "$videojuego.genero")
                        .append("partidas", new Document("$sum", 1))
                        .append("videojuegos", new Document("$addToSet", "$videojuego_id"))
                        .append("duracion", new Document("$avg", "$duracion_min"))
                        .append("listas", new Document("$push", "$participantes.jugador_id"))),
                new Document("$project", new Document("partidas", 1)
                        .append("duracion", 1)
                        .append("videojuegos", new Document("$size", "$videojuegos"))
                        .append("jugadoresUnicos", new Document("$size", unionDeListas("$listas")))),
                new Document("$sort", new Document("partidas", -1).append("_id", 1))
        ));

        return filas.stream().map(f -> new EstadisticaGenero(
                f.getString("_id"),
                entero(f, "videojuegos"),
                entero(f, "partidas"),
                entero(f, "jugadoresUnicos"),
                redondear(decimal(f, "duracion"))
        )).toList();
    }

    // ---------------------------------------------------------------- RF-46

    public ReporteCache.Resultado<Pagina<PartidaResponse>> partidasEntreFechas(
            LocalDate desde, LocalDate hasta, String videojuegoId, int pagina, int tamano) {
        if (desde == null || hasta == null) {
            throw new IllegalArgumentException("Las fechas desde y hasta son obligatorias");
        }
        if (desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha desde debe ser anterior o igual a hasta");
        }
        if (pagina < 0 || tamano < 1 || tamano > 100) {
            throw new IllegalArgumentException("La página debe ser >= 0 y el tamaño estar entre 1 y 100");
        }
        if (videojuegoId != null) {
            oid(videojuegoId, "videojuego");
        }
        return cache.obtener("partidas",
                parametros("desde", desde, "hasta", hasta, "videojuego", videojuegoId,
                        "pagina", pagina, "tamano", tamano),
                Set.of("partidas"),
                new TypeReference<>() { },
                () -> calcularPartidasEntreFechas(desde, hasta, videojuegoId, pagina, tamano));
    }

    private Pagina<PartidaResponse> calcularPartidasEntreFechas(
            LocalDate desde, LocalDate hasta, String videojuegoId, int pagina, int tamano) {
        // hasta es inclusivo: todo ese día cuenta
        // solo FINALIZADA, como el resto de reportes
        Criteria criterio = Criteria.where("fecha").gte(desde.atStartOfDay()).lt(hasta.plusDays(1).atStartOfDay())
                .and("estado").is(Partida.EstadoPartida.FINALIZADA);
        if (videojuegoId != null) {
            criterio = criterio.and("videojuegoId").is(videojuegoId);
        }
        Query query = new Query(criterio);
        long total = mongoTemplate.count(query, Partida.class);

        query.with(Sort.by(Sort.Order.asc("fecha"), Sort.Order.asc("id")))
                .skip((long) pagina * tamano)
                .limit(tamano);
        List<PartidaResponse> contenido = mongoTemplate.find(query, Partida.class).stream()
                .map(ReporteService::respuestaPartida)
                .toList();

        return new Pagina<>(contenido, pagina, tamano, total, (int) Math.ceil((double) total / tamano));
    }

    static PartidaResponse respuestaPartida(Partida p) {
        return new PartidaResponse(p.getId(), p.getVideojuegoId(), p.getTemporadaId(), p.getTorneoId(),
                p.getFecha(), p.getDuracionMinutos(), p.getModo(), p.getMapa(), p.getResultado(), p.getEstado(),
                p.getParticipantes().stream().map(x -> new PartidaResponse.ParticipanteResponse(
                        x.getJugadorId(), x.getEquipoId(), x.getPersonaje(),
                        x.getResultadoIndividual(), x.getMetricas())).toList());
    }

    // ---------------------------------------------------------------- RF-47

    public ReporteCache.Resultado<Evolucion> evolucionJugador(String jugadorId, String videojuegoId) {
        Jugador jugador = jugadorRepository.findById(jugadorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El jugador no existe"));
        return cache.obtener("evolucion",
                parametros("jugador", jugadorId, "videojuego", videojuegoId),
                Set.of("partidas", "temporadas", "estadisticas_temporada"),
                new TypeReference<>() { },
                () -> calcularEvolucion(jugador, videojuegoId));
    }

    private Evolucion calcularEvolucion(Jugador jugador, String videojuegoId) {
        ObjectId jugadorOid = oid(jugador.getId(), "jugador");
        Document filtro = filtroPartidas(videojuegoId, null).get("$match", Document.class);
        filtro.append("participantes.jugador_id", jugadorOid);

        List<Document> base = List.of(
                new Document("$match", filtro),
                new Document("$unwind", "$participantes"),
                new Document("$match", new Document("participantes.jugador_id", jugadorOid)));

        List<Document> pipeline = new ArrayList<>(base);
        pipeline.add(new Document("$group", new Document("_id", "$temporada_id")
                .append("partidas", new Document("$sum", 1))
                .append("victorias", contar("VICTORIA"))
                .append("derrotas", contar("DERROTA"))
                .append("empates", contar("EMPATE"))));
        List<Document> filas = agregar("partidas", pipeline);

        Map<String, Map<String, Double>> metricas = metricasPromedio(base, "$temporada_id");

        // Puntaje de habilidad guardado al cerrar cada temporada (RF-26/RF-27), si existe
        Document filtroEstadisticas = new Document("jugador_id", jugadorOid);
        if (videojuegoId != null) {
            filtroEstadisticas.append("videojuego_id", oid(videojuegoId, "videojuego"));
        }
        Map<String, Double> puntajes = new HashMap<>();
        for (Document f : agregar("estadisticas_temporada", List.of(
                new Document("$match", filtroEstadisticas),
                new Document("$group", new Document("_id", "$temporada_id")
                        .append("puntaje", new Document("$avg", "$puntaje_habilidad")))))) {
            if (f.get("puntaje") != null) {
                puntajes.put(id(f), redondear(decimal(f, "puntaje")));
            }
        }

        Map<String, Temporada> temporadas = porId(temporadaRepository.findAllById(ids(filas)), Temporada::getId);
        List<Document> ordenadas = new ArrayList<>(filas);
        ordenadas.sort(Comparator.comparing(
                (Document f) -> temporadas.containsKey(id(f)) ? temporadas.get(id(f)).getFechaInicio() : null,
                Comparator.nullsLast(Comparator.naturalOrder())));

        List<EvolucionTemporada> serie = new ArrayList<>();
        Double anterior = null;
        for (Document f : ordenadas) {
            String id = id(f);
            Temporada t = temporadas.get(id);
            long partidas = entero(f, "partidas");
            long victorias = entero(f, "victorias");
            double pct = porcentaje(victorias, partidas);
            serie.add(new EvolucionTemporada(id,
                    t == null ? null : t.getNombre(),
                    t == null ? null : t.getFechaInicio(),
                    partidas, victorias, entero(f, "derrotas"), entero(f, "empates"), pct,
                    anterior == null ? null : redondear(pct - anterior),
                    puntajes.get(id),
                    metricas.getOrDefault(id, Map.of())));
            anterior = pct;
        }
        return new Evolucion(jugador.getId(), jugador.getAlias(), videojuegoId, serie);
    }

    // ---------------------------------------------------------------- RF-49

    public ReporteCache.Resultado<List<GrupoJugadores>> clasificadorJugadores(String criterio) {
        String c = criterio == null ? "" : criterio.toLowerCase();
        if (!Set.of("pais", "plataforma", "genero", "nivel", "habilidad").contains(c)) {
            throw new IllegalArgumentException(
                    "Criterio inválido: use pais, plataforma, genero, nivel o habilidad");
        }
        return cache.obtener("clasificador-jugadores",
                parametros("criterio", c),
                Set.of("jugadores"),
                new TypeReference<>() { },
                () -> calcularClasificador(c));
    }

    private List<GrupoJugadores> calcularClasificador(String criterio) {
        List<Document> pipeline = new ArrayList<>();
        Object grupo = switch (criterio) {
            case "pais" -> "$pais";
            case "plataforma" -> {
                pipeline.add(new Document("$unwind", "$plataformas"));
                yield "$plataformas";
            }
            case "genero" -> {
                pipeline.add(new Document("$unwind", "$generos_favoritos"));
                yield "$generos_favoritos";
            }
            case "nivel" -> new Document("$concat", List.of("Nivel ",
                    new Document("$toString", new Document("$ifNull", List.of("$estadisticas.nivel", 1)))));
            default -> rangoHabilidad();
        };
        pipeline.add(new Document("$group", new Document("_id", grupo)
                .append("jugadores", new Document("$sum", 1))
                .append("partidas", new Document("$sum", "$estadisticas.partidas_jugadas"))
                .append("victorias", new Document("$sum", "$estadisticas.victorias"))
                .append("horas", new Document("$avg", "$estadisticas.horas_jugadas"))
                .append("nivel", new Document("$avg", "$estadisticas.nivel"))
                .append("puntaje", new Document("$avg", "$estadisticas.puntaje_habilidad"))));
        pipeline.add(new Document("$sort", new Document("jugadores", -1).append("_id", 1)));

        return agregar("jugadores", pipeline).stream().map(f -> {
            long jugadores = entero(f, "jugadores");
            long partidas = entero(f, "partidas");
            long victorias = entero(f, "victorias");
            Object nombre = f.get("_id");
            return new GrupoJugadores(
                    nombre == null ? "Sin dato" : nombre.toString(),
                    jugadores,
                    redondear((double) partidas / jugadores),
                    redondear((double) victorias / jugadores),
                    porcentaje(victorias, partidas),
                    redondear(decimal(f, "horas")),
                    redondear(decimal(f, "nivel")),
                    redondear(decimal(f, "puntaje")));
        }).toList();
    }

    // Rangos de 500 puntos de habilidad
    private static Document rangoHabilidad() {
        Object puntaje = new Document("$ifNull", List.of("$estadisticas.puntaje_habilidad", 0));
        List<Document> ramas = new ArrayList<>();
        int[] limites = {500, 1000, 1500, 2000};
        int desde = 0;
        for (int hasta : limites) {
            ramas.add(new Document("case", new Document("$lt", List.of(puntaje, hasta)))
                    .append("then", desde + "-" + (hasta - 1)));
            desde = hasta;
        }
        return new Document("$switch", new Document("branches", ramas).append("default", "2000+"));
    }

    // ---------------------------------------------------------------- utilidades

    // Promedio de cada métrica numérica, por grupo, a partir de participaciones
    private Map<String, Map<String, Double>> metricasPromedio(List<Document> base, String grupo) {
        List<Document> pipeline = new ArrayList<>(base);
        pipeline.add(new Document("$project", new Document("grupo", grupo)
                .append("m", new Document("$objectToArray",
                        new Document("$ifNull", List.of("$participantes.metricas", new Document()))))));
        pipeline.add(new Document("$unwind", "$m"));
        pipeline.add(new Document("$match", new Document("m.v", new Document("$type", "number"))));
        pipeline.add(new Document("$group", new Document("_id", new Document("grupo", "$grupo").append("k", "$m.k"))
                .append("promedio", new Document("$avg", "$m.v"))));

        Map<String, Map<String, Double>> respuesta = new HashMap<>();
        for (Document f : agregar("partidas", pipeline)) {
            Document clave = f.get("_id", Document.class);
            Object g = clave.get("grupo");
            respuesta.computeIfAbsent(g == null ? null : g.toString(), x -> new TreeMap<>())
                    .put(clave.getString("k"), redondear(decimal(f, "promedio")));
        }
        return respuesta;
    }

    private Document filtroPartidas(String videojuegoId, String temporadaId) {
        Document filtro = new Document("estado", FINALIZADA);
        if (videojuegoId != null) {
            filtro.append("videojuego_id", oid(videojuegoId, "videojuego"));
        }
        if (temporadaId != null) {
            filtro.append("temporada_id", oid(temporadaId, "temporada"));
        }
        return new Document("$match", filtro);
    }

    private static Document esResultado(String resultado) {
        return new Document("$cond", List.of(
                new Document("$eq", List.of(new Document("$toUpper", "$participantes.resultado"), resultado)),
                1, 0));
    }

    private static Document contar(String resultado) {
        return new Document("$sum", esResultado(resultado));
    }

    private static Document unionDeListas(String campo) {
        return new Document("$reduce", new Document("input", campo)
                .append("initialValue", List.of())
                .append("in", new Document("$setUnion", List.of("$$value", "$$this"))));
    }

    private List<Document> agregar(String coleccion, List<Document> pipeline) {
        return mongoTemplate.getCollection(coleccion).aggregate(pipeline).into(new ArrayList<>());
    }

    static ObjectId oid(String id, String campo) {
        if (id == null || !ObjectId.isValid(id)) {
            throw new IllegalArgumentException("Id de " + campo + " inválido: " + id);
        }
        return new ObjectId(id);
    }

    private static void validarLimite(int limite) {
        if (limite < 1 || limite > 100) {
            throw new IllegalArgumentException("El límite debe estar entre 1 y 100");
        }
    }

    private static Map<String, Object> parametros(Object... pares) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            mapa.put((String) pares[i], pares[i + 1]);
        }
        return mapa;
    }

    private static String id(Document fila) {
        Object id = fila.get("_id");
        return id == null ? null : id.toString();
    }

    private static List<String> ids(Collection<Document> filas) {
        return filas.stream().map(ReporteService::id).filter(Objects::nonNull).toList();
    }

    private static <T> Map<String, T> porId(Iterable<T> elementos, Function<T, String> id) {
        Map<String, T> mapa = new HashMap<>();
        elementos.forEach(e -> mapa.put(id.apply(e), e));
        return mapa;
    }

    private static long entero(Document fila, String campo) {
        Object valor = fila.get(campo);
        return valor instanceof Number n ? n.longValue() : 0;
    }

    private static double decimal(Document fila, String campo) {
        Object valor = fila.get(campo);
        return valor instanceof Number n ? n.doubleValue() : 0;
    }

    static double porcentaje(long parte, long total) {
        return total == 0 ? 0 : redondear(parte * 100.0 / total);
    }

    static double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }
}
