package com.example.gamerest.service;

import com.example.gamerest.dto.CambiarCapitanRequest;
import com.example.gamerest.dto.EquipoRequest;
import com.example.gamerest.dto.MiembroEquipoRequest;
import com.example.gamerest.entity.Equipo;
import com.example.gamerest.repository.EquipoRepository;
import com.example.gamerest.repository.JugadorRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EquipoServiceTest {

    private final EquipoRepository equipoRepository = mock(EquipoRepository.class);
    private final JugadorRepository jugadorRepository = mock(JugadorRepository.class);
    private final org.springframework.data.mongodb.core.MongoTemplate mongoTemplate =
            mock(org.springframework.data.mongodb.core.MongoTemplate.class);
    private final EquipoService service = new EquipoService(equipoRepository, jugadorRepository, mongoTemplate);

    // RF-15 / DEF-02: victoria suma jugada y victoria; empate solo jugada
    @Test
    void registrarPartidaSumaJugadaYVictoriaODerrota() {
        var captor = org.mockito.ArgumentCaptor.forClass(
                org.springframework.data.mongodb.core.query.Update.class);

        service.registrarPartida("e1", true, false);
        service.registrarPartida("e1", false, true);
        service.registrarPartida("e1", false, false);

        verify(mongoTemplate, org.mockito.Mockito.times(3))
                .updateFirst(any(), captor.capture(), org.mockito.ArgumentMatchers.eq(Equipo.class));
        var inc = captor.getAllValues().stream()
                .map(u -> u.getUpdateObject().get("$inc").toString()).toList();
        assertEquals("Document{{estadisticas.partidasJugadas=1, estadisticas.victorias=1}}", inc.get(0));
        assertEquals("Document{{estadisticas.partidasJugadas=1, estadisticas.derrotas=1}}", inc.get(1));
        assertEquals("Document{{estadisticas.partidasJugadas=1}}", inc.get(2));
    }

    private Equipo equipo() {
        Equipo e = new Equipo();
        e.setId("e1");
        e.setCapitanId("cap");
        e.setMiembros(new ArrayList<>(List.of(
                new Equipo.Miembro("cap", "CAPITAN", LocalDateTime.now(), null),
                new Equipo.Miembro("m1", "JUGADOR", LocalDateTime.now(), null))));
        return e;
    }

    private int estado(Runnable accion) {
        return assertThrows(ResponseStatusException.class, accion::run).getStatusCode().value();
    }

    @Test
    void crearEquipoParaOtroJugadorDevuelve403() {
        EquipoRequest request = new EquipoRequest("Equipo", "TAG", "CO", "otro");

        assertEquals(403, estado(() -> service.crearEquipo(request, "yo")));
        verify(equipoRepository, never()).save(any());
    }

    @Test
    void soloElCapitanAgregaRetiraOCambiaCapitan() {
        when(equipoRepository.findById("e1")).thenReturn(Optional.of(equipo()));

        assertEquals(403, estado(() -> service.agregarMiembro("e1", new MiembroEquipoRequest("m2", "JUGADOR"), "m1")));
        assertEquals(403, estado(() -> service.retirarMiembro("e1", "m1", "m1")));
        assertEquals(403, estado(() -> service.cambiarCapitan("e1", new CambiarCapitanRequest("m1"), "m1")));
        verify(equipoRepository, never()).save(any());
    }

    @Test
    void elCapitanRetiraUnMiembro() {
        when(equipoRepository.findById("e1")).thenReturn(Optional.of(equipo()));
        when(equipoRepository.save(any(Equipo.class))).thenAnswer(i -> i.getArgument(0));

        service.retirarMiembro("e1", "m1", "cap");

        verify(equipoRepository).save(any(Equipo.class));
    }

    @Test
    void equipoInexistenteDevuelve404() {
        when(equipoRepository.findById("nope")).thenReturn(Optional.empty());

        assertEquals(404, estado(() -> service.buscarPorId("nope")));
        assertEquals(404, estado(() -> service.retirarMiembro("nope", "m1", "cap")));
    }

    @Test
    void nombreRepetidoDevuelve409() {
        when(equipoRepository.existsByNombreIgnoreCase("Equipo")).thenReturn(true);

        assertEquals(409, estado(() -> service.crearEquipo(new EquipoRequest("Equipo", "TAG", "CO", "yo"), "yo")));
    }
}
