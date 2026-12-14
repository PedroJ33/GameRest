package com.example.gamerest.entity;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.convert.QueryMapper;
import org.springframework.data.mongodb.core.convert.UpdateMapper;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

// Las entidades deben escribir el modelo de documentos del proyecto
// (snake_case y referencias como ObjectId), que es como están los datos
// en Atlas. Si un campo se escribe con otro nombre o tipo, Spring lo lee
// como null o 0 sin avisar y las consultas por id no encuentran nada.
class MapeoDocumentosTest {

    private static final String A = "655a00000000000000000002";
    private static final String B = "655a00000000000000000009";
    private static final ObjectId OID_A = new ObjectId(A);
    private static final ObjectId OID_B = new ObjectId(B);

    // Mismas conversiones que registra Spring Boot (fechas de java.time)
    private final MongoCustomConversions conversiones = new MongoCustomConversions(List.of());
    private final MongoMappingContext contexto = crearContexto();
    private final MappingMongoConverter conversor = crearConversor();

    private MongoMappingContext crearContexto() {
        MongoMappingContext c = new MongoMappingContext();
        c.setSimpleTypeHolder(conversiones.getSimpleTypeHolder());
        return c;
    }

    private MappingMongoConverter crearConversor() {
        MappingMongoConverter c = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, contexto);
        c.setCustomConversions(conversiones);
        c.afterPropertiesSet();
        return c;
    }

    private Document escribir(Object entidad) {
        Document d = new Document();
        conversor.write(entidad, d);
        return d;
    }

    private Document sub(Document d, String campo) {
        return d.get(campo, Document.class);
    }

    @SuppressWarnings("unchecked")
    private Document primero(Document d, String campo) {
        return ((List<Document>) d.get(campo)).get(0);
    }

    @Test
    void jugador() {
        Jugador j = new Jugador();
        j.setEstadisticas(new Jugador.Estadisticas(120, 75, 45, 250.5, 20, 1850.0, 2));
        j.setLogros(List.of(new Jugador.LogroJugador(A, LocalDateTime.now())));
        j.setSiguiendo(List.of(B));

        Document d = escribir(j);

        assertEquals(Map.of(
                "partidas_jugadas", 120, "victorias", 75, "derrotas", 45,
                "horas_jugadas", 250.5, "nivel", 20, "puntaje_habilidad", 1850.0,
                "torneos_ganados", 2
        ), sub(d, "estadisticas"));
        assertEquals(OID_A, primero(d, "logros").get("logro_id"));
        assertInstanceOf(java.util.Date.class, primero(d, "logros").get("fecha_obtencion"));
        assertEquals(List.of(OID_B), d.get("siguiendo"));
    }

    @Test
    void equipo() {
        Equipo e = new Equipo();
        e.setCapitanId(A);
        e.setMiembros(List.of(new Equipo.Miembro(A, "Capitan", LocalDateTime.now(), null)));
        e.setEstadisticas(new Equipo.Estadisticas(40, 28, 12, 3));
        e.setSolicitudes(List.of(new Equipo.Solicitud(
                B, Equipo.Solicitud.Estado.PENDIENTE, LocalDateTime.now(), null)));

        Document d = escribir(e);

        assertEquals(OID_A, d.get("capitan_id"));
        assertEquals(OID_A, primero(d, "miembros").get("jugador_id"));
        assertInstanceOf(java.util.Date.class, primero(d, "miembros").get("fecha_ingreso"));
        assertEquals(OID_B, primero(d, "solicitudes").get("jugador_id"));
        assertEquals("PENDIENTE", primero(d, "solicitudes").get("estado"));
        assertInstanceOf(java.util.Date.class, primero(d, "solicitudes").get("fecha_solicitud"));
        assertEquals(Map.of(
                "partidas_jugadas", 40, "victorias", 28, "derrotas", 12, "torneos_ganados", 3
        ), sub(d, "estadisticas"));
    }

    @Test
    void partida() {
        Partida.Participante p = new Partida.Participante();
        p.setJugadorId(A);
        p.setEquipoId(B);
        p.setResultadoIndividual("VICTORIA");
        Partida partida = new Partida();
        partida.setVideojuegoId(A);
        partida.setTemporadaId(A);
        partida.setTorneoId(B);
        partida.setDuracionMinutos(35);
        partida.setParticipantes(List.of(p));

        Document d = escribir(partida);

        assertEquals(OID_A, d.get("videojuego_id"));
        assertEquals(OID_A, d.get("temporada_id"));
        assertEquals(OID_B, d.get("torneo_id"));
        assertEquals(35, d.get("duracion_min"));
        Document participante = primero(d, "participantes");
        assertEquals(OID_A, participante.get("jugador_id"));
        assertEquals(OID_B, participante.get("equipo_id"));
        assertEquals("VICTORIA", participante.get("resultado"));
    }

    @Test
    void estadisticaTemporada() {
        EstadisticaTemporada e = new EstadisticaTemporada();
        e.setJugadorId(A);
        e.setTemporadaId(A);
        e.setVideojuegoId(B);
        e.setPartidasJugadas(40);

        Document d = escribir(e);

        assertEquals(OID_A, d.get("jugador_id"));
        assertEquals(OID_A, d.get("temporada_id"));
        assertEquals(OID_B, d.get("videojuego_id"));
        assertEquals(40, d.get("partidas"));
    }

    @Test
    void torneo() {
        Torneo t = new Torneo();
        t.setVideojuegoId(A);
        t.setTemporadaId(B);
        t.setInscritos(List.of(A, B));
        t.setGanadorId(A);
        Torneo.Enfrentamiento en = new Torneo.Enfrentamiento(1, A, B, A, B);
        t.setFases(List.of(new Torneo.Fase("Final", 1, List.of(en))));

        Document d = escribir(t);

        assertEquals(OID_A, d.get("videojuego_id"));
        assertEquals(OID_B, d.get("temporada_id"));
        assertEquals(List.of(OID_A, OID_B), d.get("inscritos"));
        assertEquals(OID_A, d.get("ganador_id"));
        Document e = primero(primero(d, "fases"), "enfrentamientos");
        assertEquals(OID_A, e.get("participante_a_id"));
        assertEquals(OID_B, e.get("participante_b_id"));
        assertEquals(OID_A, e.get("ganador_id"));
        assertEquals(OID_B, e.get("partida_id"));
    }

    // Consultas y actualizaciones que TorneoService hace con MongoTemplate
    @Test
    void consultasYActualizacionesDeTorneo() {
        var entidad = contexto.getPersistentEntity(Torneo.class);
        QueryMapper consultas = new QueryMapper(conversor);
        UpdateMapper actualizaciones = new UpdateMapper(conversor);

        Document filtro = consultas.getMappedObject(
                Query.query(Criteria.where("inscritos").ne(A)).getQueryObject(), entidad);
        assertEquals(new Document("inscritos", new Document("$ne", OID_A)), filtro);

        Document alta = actualizaciones.getMappedObject(
                new Update().addToSet("inscritos", A).getUpdateObject(), entidad);
        assertEquals(OID_A, sub(alta, "$addToSet").get("inscritos"));

        Document ganador = actualizaciones.getMappedObject(
                new Update()
                        .set("fases.$[f].enfrentamientos.$[e].ganadorId", A)
                        .set("fases.$[f].enfrentamientos.$[e].partidaId", B)
                        .getUpdateObject(), entidad);
        assertEquals(new Document()
                        .append("fases.$[f].enfrentamientos.$[e].ganador_id", OID_A)
                        .append("fases.$[f].enfrentamientos.$[e].partida_id", OID_B),
                sub(ganador, "$set"));
    }

    @Test
    void resena() {
        Resena r = new Resena(null, A, B, 4, "Muy bueno", LocalDateTime.now());

        Document d = escribir(r);

        assertEquals(OID_A, d.get("jugador_id"));
        assertEquals(OID_B, d.get("videojuego_id"));
        assertEquals(4, d.get("calificacion"));
    }
}
