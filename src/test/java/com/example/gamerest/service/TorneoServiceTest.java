package com.example.gamerest.service;

import com.example.gamerest.dto.TorneoRequest;
import com.example.gamerest.entity.Torneo;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.dto.FaseRequest;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.TorneoRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import com.mongodb.client.result.UpdateResult;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TorneoServiceTest {

    private final TorneoRepository torneoRepository = mock(TorneoRepository.class);
    private final VideojuegoRepository videojuegoRepository = mock(VideojuegoRepository.class);
    private final JugadorRepository jugadorRepository = mock(JugadorRepository.class);
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final ClasificacionCache cache = mock(ClasificacionCache.class);
    private final TorneoService service = new TorneoService(
            torneoRepository, videojuegoRepository, jugadorRepository, mongoTemplate, cache);

    private TorneoRequest request() {
        TorneoRequest r = new TorneoRequest();
        r.setNombre("Copa");
        r.setVideojuegoId("v1");
        r.setTemporadaId("t1");
        r.setFechaInicio(LocalDate.of(2026, 1, 1));
        r.setFechaFin(LocalDate.of(2026, 2, 1));
        r.setFormato(Torneo.Formato.LIGA);
        r.setTipo(Torneo.Tipo.INDIVIDUAL);
        return r;
    }

    private Torneo torneo(List<String> inscritos) {
        Torneo t = new Torneo();
        t.setId("x");
        t.setInscritos(new ArrayList<>(inscritos));
        return t;
    }

    private List<String> participantes(int n) {
        return java.util.stream.IntStream.rangeClosed(1, n).mapToObj(i -> "j" + i).toList();
    }

    private Torneo torneo(Torneo.Estado estado, List<String> inscritos) {
        Torneo t = torneo(inscritos);
        t.setEstado(estado);
        return t;
    }

    @Test
    void crearIniciaEnInscripciones() {
        Videojuego v = new Videojuego();
        v.setActivo(true);
        when(videojuegoRepository.findById("v1")).thenReturn(Optional.of(v));
        when(torneoRepository.save(any(Torneo.class))).thenAnswer(i -> i.getArgument(0));

        assertEquals(Torneo.Estado.INSCRIPCIONES, service.crear(request()).getEstado());
    }

    @Test
    void crearRechazaFechasInvertidas() {
        TorneoRequest r = request();
        r.setFechaFin(LocalDate.of(2025, 1, 1));

        assertThrows(ResponseStatusException.class, () -> service.crear(r));
        verify(torneoRepository, never()).save(any());
    }

    @Test
    void crearRechazaVideojuegoInexistente() {
        when(videojuegoRepository.findById("v1")).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () -> service.crear(request()));
    }

    @Test
    void inscribirRechazaDuplicado() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(torneo(List.of("j1"))));

        assertThrows(ResponseStatusException.class, () -> service.inscribir("x", "j1"));
    }

    @Test
    void inscribirRechazaSiYaNoEstaEnInscripciones() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(torneo(List.of())));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(0, 0L, null));

        assertThrows(ResponseStatusException.class, () -> service.inscribir("x", "j1"));
    }

    @Test
    void retirarRechazaSiNoEstabaInscrito() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(torneo(List.of())));

        assertThrows(ResponseStatusException.class, () -> service.retirarInscripcion("x", "j1"));
    }

    @Test
    void iniciarRechazaConMenosDeDieciseisInscritos() {
        when(torneoRepository.findById("x"))
                .thenReturn(Optional.of(torneo(Torneo.Estado.INSCRIPCIONES, participantes(15))));

        assertThrows(ResponseStatusException.class, () -> service.iniciar("x"));
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void iniciarRechazaSiNoEstaEnInscripciones() {
        when(torneoRepository.findById("x"))
                .thenReturn(Optional.of(torneo(Torneo.Estado.EN_CURSO, participantes(16))));

        assertThrows(ResponseStatusException.class, () -> service.iniciar("x"));
    }

    @Test
    void iniciarRechazaSiLaOperacionAtomicaNoCoincide() {
        when(torneoRepository.findById("x"))
                .thenReturn(Optional.of(torneo(Torneo.Estado.INSCRIPCIONES, participantes(16))));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(0, 0L, null));

        assertThrows(ResponseStatusException.class, () -> service.iniciar("x"));
    }

    @Test
    void finalizarRechazaSiNoEstaEnCurso() {
        when(torneoRepository.findById("x"))
                .thenReturn(Optional.of(torneo(Torneo.Estado.INSCRIPCIONES, List.of("j1", "j2"))));

        assertThrows(ResponseStatusException.class, () -> service.finalizar("x", "j1"));
    }

    @Test
    void finalizarRechazaGanadorNoInscrito() {
        when(torneoRepository.findById("x"))
                .thenReturn(Optional.of(torneo(Torneo.Estado.EN_CURSO, List.of("j1", "j2"))));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.finalizar("x", "otro"));
        assertEquals(400, e.getStatusCode().value());
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void cancelarRechazaTorneoFinalizado() {
        when(torneoRepository.findById("x"))
                .thenReturn(Optional.of(torneo(Torneo.Estado.FINALIZADO, participantes(16))));

        assertThrows(ResponseStatusException.class, () -> service.cancelar("x"));
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void cancelarRechazaTorneoYaCancelado() {
        when(torneoRepository.findById("x"))
                .thenReturn(Optional.of(torneo(Torneo.Estado.CANCELADO, List.of())));

        assertThrows(ResponseStatusException.class, () -> service.cancelar("x"));
    }

    @Test
    void cancelarRechazaSiLaOperacionAtomicaNoCoincide() {
        when(torneoRepository.findById("x"))
                .thenReturn(Optional.of(torneo(Torneo.Estado.EN_CURSO, participantes(16))));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(0, 0L, null));

        assertThrows(ResponseStatusException.class, () -> service.cancelar("x"));
    }

    // ---------- Validación de jugadores inscritos ----------

    @Test
    void inscribirRechazaJugadorInexistenteEnTorneoIndividual() {
        Torneo t = torneo(Torneo.Estado.INSCRIPCIONES, List.of());
        t.setTipo(Torneo.Tipo.INDIVIDUAL);
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));
        when(jugadorRepository.existsById("fantasma")).thenReturn(false);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.inscribir("x", "fantasma"));
        assertEquals(400, e.getStatusCode().value());
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void inscribirEnTorneoDeEquiposNoConsultaJugadores() {
        Torneo t = torneo(Torneo.Estado.INSCRIPCIONES, List.of());
        t.setTipo(Torneo.Tipo.EQUIPOS);
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.inscribir("x", "equipo1");

        verify(jugadorRepository, never()).existsById(any());
    }

    // ---------- Fases y rondas ----------

    private FaseRequest fase(String... parejas) {
        FaseRequest f = new FaseRequest();
        f.setNombre("Ronda");
        List<FaseRequest.EnfrentamientoRequest> lista = new ArrayList<>();
        for (int i = 0; i < parejas.length; i += 2) {
            FaseRequest.EnfrentamientoRequest e = new FaseRequest.EnfrentamientoRequest();
            e.setParticipanteAId(parejas[i]);
            e.setParticipanteBId(parejas[i + 1]);
            lista.add(e);
        }
        f.setEnfrentamientos(lista);
        return f;
    }

    private Torneo enCurso(Torneo.Formato formato, List<Torneo.Fase> fases) {
        Torneo t = torneo(Torneo.Estado.EN_CURSO, List.of("a", "b", "c", "d"));
        t.setFormato(formato);
        t.setFases(new ArrayList<>(fases));
        return t;
    }

    private Torneo.Fase faseGuardada(int orden, String[][] parejasYGanador) {
        List<Torneo.Enfrentamiento> es = new ArrayList<>();
        for (int i = 0; i < parejasYGanador.length; i++) {
            String[] p = parejasYGanador[i];
            es.add(new Torneo.Enfrentamiento(i + 1, p[0], p[1], p.length > 2 ? p[2] : null));
        }
        return new Torneo.Fase("Ronda", orden, es);
    }

    @Test
    void agregarFaseRechazaSiNoEstaEnCurso() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(
                torneo(Torneo.Estado.INSCRIPCIONES, List.of("a", "b"))));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.agregarFase("x", fase("a", "b")));
        assertEquals(409, e.getStatusCode().value());
    }

    @Test
    void agregarFaseRechazaParticipanteNoInscrito() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(enCurso(Torneo.Formato.LIGA, List.of())));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.agregarFase("x", fase("a", "zzz")));
        assertEquals(400, e.getStatusCode().value());
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void agregarFaseRechazaEnfrentamientoContraSiMismo() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(enCurso(Torneo.Formato.LIGA, List.of())));

        assertThrows(ResponseStatusException.class, () -> service.agregarFase("x", fase("a", "a")));
    }

    @Test
    void eliminacionRechazaParticipanteRepetidoEnLaMismaFase() {
        when(torneoRepository.findById("x")).thenReturn(
                Optional.of(enCurso(Torneo.Formato.ELIMINACION_DIRECTA, List.of())));

        assertThrows(ResponseStatusException.class, () -> service.agregarFase("x", fase("a", "b", "a", "c")));
    }

    @Test
    void ligaPermiteQueUnParticipanteJuegueVariasVecesEnLaFase() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(enCurso(Torneo.Formato.LIGA, List.of())));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.agregarFase("x", fase("a", "b", "a", "c"));

        verify(mongoTemplate).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void eliminacionRechazaSiLaFaseAnteriorTieneEnfrentamientosSinGanador() {
        Torneo.Fase anterior = faseGuardada(1, new String[][]{{"a", "b", "a"}, {"c", "d"}});
        when(torneoRepository.findById("x")).thenReturn(
                Optional.of(enCurso(Torneo.Formato.ELIMINACION_DIRECTA, List.of(anterior))));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.agregarFase("x", fase("a", "c")));
        assertEquals(409, e.getStatusCode().value());
    }

    @Test
    void eliminacionRechazaSiLaSiguienteRondaNoSonLosGanadores() {
        Torneo.Fase anterior = faseGuardada(1, new String[][]{{"a", "b", "a"}, {"c", "d", "c"}});
        when(torneoRepository.findById("x")).thenReturn(
                Optional.of(enCurso(Torneo.Formato.ELIMINACION_DIRECTA, List.of(anterior))));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.agregarFase("x", fase("a", "d")));
        assertEquals(400, e.getStatusCode().value());
    }

    @Test
    void eliminacionRechazaFasesDespuesDeLaFinal() {
        Torneo.Fase finalFase = faseGuardada(1, new String[][]{{"a", "b", "a"}});
        when(torneoRepository.findById("x")).thenReturn(
                Optional.of(enCurso(Torneo.Formato.ELIMINACION_DIRECTA, List.of(finalFase))));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.agregarFase("x", fase("a", "b")));
        assertEquals(409, e.getStatusCode().value());
    }

    @Test
    void eliminacionAceptaLaSiguienteRondaConLosGanadores() {
        Torneo.Fase anterior = faseGuardada(1, new String[][]{{"a", "b", "a"}, {"c", "d", "c"}});
        when(torneoRepository.findById("x")).thenReturn(
                Optional.of(enCurso(Torneo.Formato.ELIMINACION_DIRECTA, List.of(anterior))));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.agregarFase("x", fase("a", "c"));

        verify(mongoTemplate).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void ganadorDeEnfrentamientoDebeSerUnoDeSusParticipantes() {
        Torneo.Fase f = faseGuardada(1, new String[][]{{"a", "b"}});
        when(torneoRepository.findById("x")).thenReturn(Optional.of(enCurso(Torneo.Formato.LIGA, List.of(f))));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.registrarGanadorEnfrentamiento("x", 1, 1, "c"));
        assertEquals(400, e.getStatusCode().value());
    }

    @Test
    void ganadorDeEnfrentamientoNoSePuedeCambiar() {
        Torneo.Fase f = faseGuardada(1, new String[][]{{"a", "b", "a"}});
        when(torneoRepository.findById("x")).thenReturn(Optional.of(enCurso(Torneo.Formato.LIGA, List.of(f))));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.registrarGanadorEnfrentamiento("x", 1, 1, "b"));
        assertEquals(409, e.getStatusCode().value());
    }

    @Test
    void ganadorEnFaseOEnfrentamientoInexistenteDa404() {
        Torneo.Fase f = faseGuardada(1, new String[][]{{"a", "b"}});
        when(torneoRepository.findById("x")).thenReturn(Optional.of(enCurso(Torneo.Formato.LIGA, List.of(f))));

        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.registrarGanadorEnfrentamiento("x", 9, 1, "a")).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.registrarGanadorEnfrentamiento("x", 1, 9, "a")).getStatusCode().value());
    }

    @Test
    void clasificacionOrdenaPorPuntosYComparteEmpates() {
        Torneo t = torneo(Torneo.Estado.EN_CURSO, List.of("a", "b", "c", "d"));
        Torneo.Fase f = new Torneo.Fase("R1", 1, new ArrayList<>(List.of(
                new Torneo.Enfrentamiento(1, "a", "b", "a"),
                new Torneo.Enfrentamiento(2, "c", "d", "c"),
                new Torneo.Enfrentamiento(3, "a", "c", null))));
        t.setFases(new ArrayList<>(List.of(f)));
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));

        when(cache.leer("x")).thenReturn(Optional.empty());

        var tabla = service.clasificacion("x");

        assertEquals(List.of("a", "c", "b", "d"),
                tabla.stream().map(p -> p.participanteId()).toList());
        assertEquals(List.of(1, 1, 3, 3),
                tabla.stream().map(p -> p.posicion()).toList());
        assertEquals(3, tabla.get(0).puntos());
        assertEquals(1, tabla.get(0).jugados());
        assertEquals(1, tabla.get(2).perdidos());
    }

    @Test
    void clasificacionUsaRedisSiHayCopia() {
        var copia = List.of(new com.example.gamerest.dto.PosicionResponse(1, "a", 0, 0, 0, 0));
        when(cache.leer("x")).thenReturn(Optional.of(copia));

        assertEquals(copia, service.clasificacion("x"));
        verify(torneoRepository, never()).findById("x");
    }
}
