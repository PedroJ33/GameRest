package com.example.gamerest.service;

import com.example.gamerest.dto.TorneoRequest;
import com.example.gamerest.entity.Torneo;
import com.example.gamerest.entity.Videojuego;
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
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final TorneoService service =
            new TorneoService(torneoRepository, videojuegoRepository, mongoTemplate);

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
}
