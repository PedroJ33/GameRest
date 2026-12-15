package com.example.gamerest.service;

import com.example.gamerest.dto.TorneoRequest;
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
    private final EquipoRepository equipoRepository = mock(EquipoRepository.class);
    private final TemporadaRepository temporadaRepository = mock(TemporadaRepository.class);
    private final PartidaRepository partidaRepository = mock(PartidaRepository.class);
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final ClasificacionCache cache = mock(ClasificacionCache.class);
    private final LogroService logroService = mock(LogroService.class);
    private final TorneoService service = new TorneoService(
            torneoRepository, videojuegoRepository, jugadorRepository, equipoRepository,
            temporadaRepository, partidaRepository, mongoTemplate, cache, logroService,
            mock(ReporteCache.class));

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

    private Temporada temporada() {
        Temporada t = new Temporada();
        t.setFechaInicio(LocalDate.of(2026, 1, 1));
        t.setFechaFin(LocalDate.of(2026, 12, 31));
        return t;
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
        when(temporadaRepository.findById("t1")).thenReturn(Optional.of(temporada()));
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
    void iniciarRechazaConMenosDeDieciseisJugadores() {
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
        when(equipoRepository.existsById("equipo1")).thenReturn(true);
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

    // RF-23 / DEF-08: el empate (partida sin ganador) da 1 punto y se cuenta
    @Test
    void clasificacionPuntuaEmpatesYDesempataPorDiferencia() {
        Torneo t = torneo(Torneo.Estado.EN_CURSO, List.of("a", "b", "c"));
        t.setFormato(Torneo.Formato.LIGA);
        Torneo.Enfrentamiento empate = new Torneo.Enfrentamiento(1, "a", "b", null, "p1");
        Torneo.Fase f = new Torneo.Fase("J1", 1, new ArrayList<>(List.of(
                empate,
                new Torneo.Enfrentamiento(2, "a", "c", "a"),
                new Torneo.Enfrentamiento(3, "b", "c", "c"))));
        t.setFases(new ArrayList<>(List.of(f)));
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));
        when(cache.leer("x")).thenReturn(Optional.empty());

        var tabla = service.clasificacion("x");

        // a: 1G 1E = 4 pts, +1 | c: 1G 1P = 3 pts, 0 | b: 1E 1P = 1 pt, -1
        assertEquals(List.of("a", "c", "b"),
                tabla.stream().map(p -> p.participanteId()).toList());
        assertEquals(4, tabla.get(0).puntos());
        assertEquals(1, tabla.get(0).empatados());
        assertEquals(1, tabla.get(0).diferencia());
        assertEquals(-1, tabla.get(2).diferencia());
        assertEquals(1, tabla.get(2).puntos());
        assertEquals(2, tabla.get(2).jugados());
    }

    @Test
    void clasificacionUsaRedisSiHayCopia() {
        var copia = List.of(new com.example.gamerest.dto.PosicionResponse(1, "a", 0, 0, 0, 0, 0, 0));
        when(cache.leer("x")).thenReturn(Optional.of(copia));

        assertEquals(copia, service.clasificacion("x"));
        verify(torneoRepository, never()).findById("x");
    }

    @Test
    void iniciarAceptaOchoEquiposPeroNoSieteNiOchoJugadores() {
        Torneo equipos = torneo(Torneo.Estado.INSCRIPCIONES, participantes(7));
        equipos.setTipo(Torneo.Tipo.EQUIPOS);
        when(torneoRepository.findById("x")).thenReturn(Optional.of(equipos));
        assertThrows(ResponseStatusException.class, () -> service.iniciar("x"));

        Torneo ocho = torneo(Torneo.Estado.INSCRIPCIONES, participantes(8));
        ocho.setTipo(Torneo.Tipo.EQUIPOS);
        when(torneoRepository.findById("x")).thenReturn(Optional.of(ocho));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));
        service.iniciar("x");

        Torneo jugadores = torneo(Torneo.Estado.INSCRIPCIONES, participantes(8));
        jugadores.setTipo(Torneo.Tipo.INDIVIDUAL);
        when(torneoRepository.findById("x")).thenReturn(Optional.of(jugadores));
        assertThrows(ResponseStatusException.class, () -> service.iniciar("x"));
    }

    private Torneo eliminacionConFinal(String ganadorFinal) {
        Torneo t = enCurso(Torneo.Formato.ELIMINACION_DIRECTA, List.of(
                new Torneo.Fase("Final", 1, List.of(
                        new Torneo.Enfrentamiento(1, "j1", "j2", ganadorFinal)))));
        t.setInscritos(new ArrayList<>(List.of("j1", "j2")));
        return t;
    }

    @Test
    void finalizarEliminacionRechazaSiLaFinalNoSeHaJugado() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(eliminacionConFinal(null)));

        assertThrows(ResponseStatusException.class, () -> service.finalizar("x", "j1"));
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void finalizarEliminacionRechazaCampeonDistintoAlDeLaFinal() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(eliminacionConFinal("j1")));

        assertThrows(ResponseStatusException.class, () -> service.finalizar("x", "j2"));
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void finalizarEliminacionAceptaAlGanadorDeLaFinal() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(eliminacionConFinal("j1")));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.finalizar("x", "j1");
        verify(mongoTemplate).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void finalizarIndividualSumaTorneoYEvaluaLogrosDelGanador() {
        Torneo t = enCurso(Torneo.Formato.LIGA, List.of(
                new Torneo.Fase("J1", 1, List.of(
                        new Torneo.Enfrentamiento(1, "j1", "j2", "j1")))));
        t.setTipo(Torneo.Tipo.INDIVIDUAL);
        t.setInscritos(new ArrayList<>(List.of("j1", "j2")));
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.finalizar("x", "j1");

        verify(mongoTemplate).updateMulti(any(), any(), eq(Jugador.class));
        verify(logroService).evaluarLogros("j1");
        verify(logroService, never()).evaluarLogros("j2");
    }

    @Test
    void finalizarDeEquiposSumaAlEquipoYASusMiembrosActivos() {
        Torneo t = enCurso(Torneo.Formato.LIGA, List.of(
                new Torneo.Fase("J1", 1, List.of(
                        new Torneo.Enfrentamiento(1, "e1", "e2", "e1")))));
        t.setTipo(Torneo.Tipo.EQUIPOS);
        t.setInscritos(new ArrayList<>(List.of("e1", "e2")));
        Equipo e = new Equipo();
        e.setMiembros(List.of(
                new Equipo.Miembro("j1", "Capitan", null, null),
                new Equipo.Miembro("j2", "Jugador", null, null),
                new Equipo.Miembro("j3", "Jugador", null, java.time.LocalDateTime.now())));
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));
        when(equipoRepository.findById("e1")).thenReturn(Optional.of(e));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.finalizar("x", "e1");

        verify(mongoTemplate).updateFirst(any(), any(), eq(Equipo.class));
        verify(logroService).evaluarLogros("j1");
        verify(logroService).evaluarLogros("j2");
        verify(logroService, never()).evaluarLogros("j3");
    }

    @Test
    void finalizarLigaExigeQueElCampeonEncabeceLaClasificacion() {
        Torneo t = enCurso(Torneo.Formato.LIGA, List.of(
                new Torneo.Fase("J1", 1, List.of(
                        new Torneo.Enfrentamiento(1, "j1", "j2", "j1")))));
        t.setInscritos(new ArrayList<>(List.of("j1", "j2")));
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));

        assertThrows(ResponseStatusException.class, () -> service.finalizar("x", "j2"));
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void iniciarEliminacionRechazaCantidadQueNoEsPotenciaDeDos() {
        Torneo t = torneo(Torneo.Estado.INSCRIPCIONES, participantes(20));
        t.setFormato(Torneo.Formato.ELIMINACION_DIRECTA);
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.iniciar("x"));
        assertEquals(409, e.getStatusCode().value());
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void iniciarLigaAceptaCantidadQueNoEsPotenciaDeDos() {
        Torneo t = torneo(Torneo.Estado.INSCRIPCIONES, participantes(20));
        t.setFormato(Torneo.Formato.LIGA);
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.iniciar("x");
        verify(mongoTemplate).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void eliminacionRechazaPrimeraRondaQueNoIncluyeATodosLosInscritos() {
        when(torneoRepository.findById("x")).thenReturn(
                Optional.of(enCurso(Torneo.Formato.ELIMINACION_DIRECTA, List.of())));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.agregarFase("x", fase("a", "b")));
        assertEquals(400, e.getStatusCode().value());
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void crearRechazaTemporadaInexistente() {
        Videojuego v = new Videojuego();
        v.setActivo(true);
        when(videojuegoRepository.findById("v1")).thenReturn(Optional.of(v));
        when(temporadaRepository.findById("t1")).thenReturn(Optional.empty());

        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.crear(request())).getStatusCode().value());
        verify(torneoRepository, never()).save(any());
    }

    @Test
    void crearRechazaFechasFueraDeLaTemporada() {
        Videojuego v = new Videojuego();
        v.setActivo(true);
        when(videojuegoRepository.findById("v1")).thenReturn(Optional.of(v));
        when(temporadaRepository.findById("t1")).thenReturn(Optional.of(temporada()));
        TorneoRequest r = request();
        r.setFechaFin(LocalDate.of(2027, 1, 1));

        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.crear(r)).getStatusCode().value());
    }

    @Test
    void inscribirEquipoValidaQueElEquipoExista() {
        Torneo t = torneo(Torneo.Estado.INSCRIPCIONES, List.of());
        t.setTipo(Torneo.Tipo.EQUIPOS);
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));
        when(equipoRepository.existsById("e1")).thenReturn(false);

        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.inscribir("x", "e1")).getStatusCode().value());
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    // ---- D-05: asociar partidas ----

    private Torneo torneoConPartida() {
        Torneo t = enCurso(Torneo.Formato.LIGA,
                List.of(faseGuardada(1, new String[][]{{"a", "b"}})));
        t.setTipo(Torneo.Tipo.INDIVIDUAL);
        t.setVideojuegoId("v1");
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));
        return t;
    }

    private Partida.Participante participante(String jugador, String equipo, String resultado) {
        Partida.Participante p = new Partida.Participante();
        p.setJugadorId(jugador);
        p.setEquipoId(equipo);
        p.setResultadoIndividual(resultado);
        return p;
    }

    // Partida de "x"/"v1" finalizada con los participantes dados
    private Partida partida(Partida.Participante... participantes) {
        Partida d = new Partida();
        d.setTorneoId("x");
        d.setVideojuegoId("v1");
        d.setEstado(Partida.EstadoPartida.FINALIZADA);
        d.setParticipantes(new ArrayList<>(List.of(participantes)));
        when(partidaRepository.findById("p1")).thenReturn(Optional.of(d));
        return d;
    }

    private Partida duelo(String resultadoA, String resultadoB) {
        return partida(participante("a", null, resultadoA), participante("b", null, resultadoB));
    }

    private int asociarYObtenerEstado() {
        return assertThrows(ResponseStatusException.class,
                () -> service.asociarPartida("x", 1, 1, "p1")).getStatusCode().value();
    }

    @Test
    void asociarPartidaTomaElGanadorDeLaPartida() {
        torneoConPartida();
        duelo("DERROTA", "VICTORIA");
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.asociarPartida("x", 1, 1, "p1");

        verify(mongoTemplate).updateFirst(any(), any(), eq(Torneo.class));
        verify(cache).invalidar("x");
    }

    @Test
    void asociarPartidaEnTorneoDeEquiposGanaElEquipoConVictoria() {
        Torneo t = torneoConPartida();
        t.setTipo(Torneo.Tipo.EQUIPOS);
        partida(participante("j1", "a", "VICTORIA"), participante("j2", "a", "VICTORIA"),
                participante("j3", "b", "DERROTA"), participante("j4", "b", "DERROTA"));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.asociarPartida("x", 1, 1, "p1");

        verify(mongoTemplate).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void asociarPartidaEnTorneoDeEquiposExigeEquipoEnCadaParticipante() {
        Torneo t = torneoConPartida();
        t.setTipo(Torneo.Tipo.EQUIPOS);
        partida(participante("a", null, "VICTORIA"), participante("b", null, "DERROTA"));

        assertEquals(400, asociarYObtenerEstado());
    }

    @Test
    void asociarPartidaRechazaPartidaInexistente() {
        torneoConPartida();
        when(partidaRepository.findById("p1")).thenReturn(Optional.empty());

        assertEquals(404, asociarYObtenerEstado());
    }

    @Test
    void asociarPartidaRechazaOtroVideojuegoOTorneo() {
        torneoConPartida();
        duelo("VICTORIA", "DERROTA").setVideojuegoId("otro");
        assertEquals(400, asociarYObtenerEstado());

        Partida d = duelo("VICTORIA", "DERROTA");
        d.setTorneoId("otro");
        assertEquals(400, asociarYObtenerEstado());
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void asociarPartidaExigePartidaFinalizada() {
        torneoConPartida();
        duelo("VICTORIA", "DERROTA").setEstado(Partida.EstadoPartida.EN_CURSO);

        assertEquals(409, asociarYObtenerEstado());
    }

    @Test
    void asociarPartidaExigeLosParticipantesDelEnfrentamiento() {
        torneoConPartida();
        partida(participante("a", null, "VICTORIA"), participante("c", null, "DERROTA"));
        assertEquals(400, asociarYObtenerEstado());

        partida(participante("a", null, "VICTORIA"), participante("zz", null, "DERROTA"));
        assertEquals(400, asociarYObtenerEstado());
    }

    @Test
    void asociarPartidaExigeUnUnicoGanador() {
        torneoConPartida().setFormato(Torneo.Formato.ELIMINACION_DIRECTA);
        duelo("EMPATE", "EMPATE");

        assertEquals(409, asociarYObtenerEstado());
    }

    // DEF-08: en liga una partida empatada decide el enfrentamiento sin ganador
    @Test
    void asociarPartidaEmpatadaEnLigaGuardaLaPartidaSinGanador() {
        torneoConPartida();
        duelo("EMPATE", "EMPATE");
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.asociarPartida("x", 1, 1, "p1");

        var captor = org.mockito.ArgumentCaptor.forClass(
                org.springframework.data.mongodb.core.query.Update.class);
        verify(mongoTemplate).updateFirst(any(), captor.capture(), eq(Torneo.class));
        var set = captor.getValue().getUpdateObject().get("$set").toString();
        org.junit.jupiter.api.Assertions.assertTrue(set.contains("partidaId"));
        org.junit.jupiter.api.Assertions.assertFalse(set.contains("ganadorId"));
    }

    @Test
    void asociarPartidaNoSePuedeRepetirNiSobreEnfrentamientoConGanador() {
        Torneo t = torneoConPartida();
        t.getFases().get(0).getEnfrentamientos().add(
                new Torneo.Enfrentamiento(2, "c", "d", null, "p1"));
        duelo("VICTORIA", "DERROTA");
        assertEquals(409, asociarYObtenerEstado());

        t.getFases().get(0).getEnfrentamientos().get(0).setGanadorId("a");
        t.getFases().get(0).getEnfrentamientos().get(1).setPartidaId(null);
        assertEquals(409, asociarYObtenerEstado());
    }

    @Test
    void asociarPartidaSoloEnTorneoEnCurso() {
        Torneo t = torneoConPartida();
        t.setEstado(Torneo.Estado.FINALIZADO);

        assertEquals(409, asociarYObtenerEstado());
    }

    // ---- D-05: campeón calculado y asociación automática ----

    @Test
    void finalizarSinGanadorEnEliminacionTomaAlGanadorDeLaFinal() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(eliminacionConFinal("j2")));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.finalizar("x", null);

        verify(mongoTemplate).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void finalizarSinGanadorEnEliminacionExigeLaFinalJugada() {
        when(torneoRepository.findById("x")).thenReturn(Optional.of(eliminacionConFinal(null)));

        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.finalizar("x", "")).getStatusCode().value());
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void finalizarSinGanadorEnLigaTomaAlLider() {
        Torneo t = enCurso(Torneo.Formato.LIGA, List.of(
                new Torneo.Fase("J1", 1, List.of(
                        new Torneo.Enfrentamiento(1, "j1", "j2", "j1")))));
        t.setInscritos(new ArrayList<>(List.of("j1", "j2")));
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.finalizar("x", null);

        verify(mongoTemplate).updateFirst(any(), any(), eq(Torneo.class));
        verify(logroService).evaluarLogros("j1");
    }

    @Test
    void finalizarSinGanadorEnLigaPideGanadorSiNoHayUnicoLider() {
        Torneo t = enCurso(Torneo.Formato.LIGA, List.of());
        t.setInscritos(new ArrayList<>(List.of("j1", "j2")));
        when(torneoRepository.findById("x")).thenReturn(Optional.of(t));

        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.finalizar("x", null)).getStatusCode().value());
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void partidaDeTorneoSeAsociaSolaAlEnfrentamientoPendiente() {
        torneoConPartida();
        Partida d = duelo("DERROTA", "VICTORIA");
        d.setId("p1");
        when(mongoTemplate.updateFirst(any(), any(), eq(Torneo.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        assertEquals(true, service.asociarPartidaSiCorresponde(d));
        verify(cache).invalidar("x");
    }

    @Test
    void partidaSinEnfrentamientoQueCoincidaNoSeAsocia() {
        torneoConPartida();
        Partida d = partida(participante("c", null, "VICTORIA"), participante("d", null, "DERROTA"));
        d.setId("p1");

        assertEquals(false, service.asociarPartidaSiCorresponde(d));
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void partidaEmpatadaEnEliminacionNoSeAsociaPeroNoFalla() {
        torneoConPartida().setFormato(Torneo.Formato.ELIMINACION_DIRECTA);
        Partida d = duelo("EMPATE", "EMPATE");
        d.setId("p1");

        assertEquals(false, service.asociarPartidaSiCorresponde(d));
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Torneo.class));
    }

    @Test
    void partidaSinTorneoNoSeAsocia() {
        Partida d = new Partida();
        d.setEstado(Partida.EstadoPartida.FINALIZADA);

        assertEquals(false, service.asociarPartidaSiCorresponde(d));
        verify(torneoRepository, never()).findById(any());
    }
}
