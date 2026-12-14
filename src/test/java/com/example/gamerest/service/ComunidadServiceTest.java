package com.example.gamerest.service;

import com.example.gamerest.entity.Equipo;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.repository.EquipoRepository;
import com.example.gamerest.repository.JugadorRepository;
import com.mongodb.client.result.UpdateResult;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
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

class ComunidadServiceTest {

    private final JugadorRepository jugadorRepository = mock(JugadorRepository.class);
    private final EquipoRepository equipoRepository = mock(EquipoRepository.class);
    private final EquipoService equipoService = mock(EquipoService.class);
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final ComunidadService service = new ComunidadService(
            jugadorRepository, equipoRepository, mock(JugadorService.class),
            equipoService, mongoTemplate);

    private int estado(Runnable accion) {
        return assertThrows(ResponseStatusException.class, accion::run)
                .getStatusCode().value();
    }

    private Equipo equipoDe(String capitan) {
        Equipo e = new Equipo();
        e.setId("e1");
        e.setCapitanId(capitan);
        return e;
    }

    private UpdateResult coincide(long n) {
        return UpdateResult.acknowledged(n, n, null);
    }

    @Test
    void noSePuedeSeguirUnoMismo() {
        assertEquals(400, estado(() -> service.seguir("j1", "j1")));
    }

    @Test
    void seguirRechazaJugadorInexistente() {
        when(jugadorRepository.findById("j2")).thenReturn(Optional.empty());
        assertEquals(404, estado(() -> service.seguir("j1", "j2")));
    }

    @Test
    void seguirDosVecesDa409() {
        when(jugadorRepository.findById(any())).thenReturn(Optional.of(new Jugador()));
        when(mongoTemplate.updateFirst(any(), any(), eq(Jugador.class))).thenReturn(coincide(0));
        assertEquals(409, estado(() -> service.seguir("j1", "j2")));
    }

    @Test
    void dejarDeSeguirAQuienNoSeSigueDa404() {
        when(mongoTemplate.updateFirst(any(), any(), eq(Jugador.class))).thenReturn(coincide(0));
        assertEquals(404, estado(() -> service.dejarDeSeguir("j1", "j2")));
    }

    @Test
    void solicitarRechazaSiYaEsMiembroActivoDeUnEquipo() {
        Equipo otro = equipoDe("c");
        otro.setMiembros(List.of(new Equipo.Miembro("j1", "JUGADOR", LocalDateTime.now(), null)));
        when(equipoRepository.findById("e1")).thenReturn(Optional.of(equipoDe("c")));
        when(jugadorRepository.findById("j1")).thenReturn(Optional.of(new Jugador()));
        when(equipoRepository.findByMiembrosJugadorId("j1")).thenReturn(List.of(otro));

        assertEquals(409, estado(() -> service.solicitarIngreso("e1", "j1")));
        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(Equipo.class));
    }

    @Test
    void solicitarConPendienteExistenteDa409() {
        when(equipoRepository.findById("e1")).thenReturn(Optional.of(equipoDe("c")));
        when(jugadorRepository.findById("j1")).thenReturn(Optional.of(new Jugador()));
        when(equipoRepository.findByMiembrosJugadorId("j1")).thenReturn(List.of());
        when(mongoTemplate.updateFirst(any(), any(), eq(Equipo.class))).thenReturn(coincide(0));

        assertEquals(409, estado(() -> service.solicitarIngreso("e1", "j1")));
    }

    @Test
    void soloElCapitanRespondeSolicitudes() {
        when(equipoRepository.findById("e1")).thenReturn(Optional.of(equipoDe("c")));

        assertEquals(403, estado(() -> service.aceptar("e1", "j1", "otro")));
        assertEquals(403, estado(() -> service.rechazar("e1", "j1", "otro")));
        verify(equipoService, never()).agregarMiembro(any(), any(), any());
    }

    @Test
    void aceptarSinSolicitudPendienteDa404YNoAgregaMiembro() {
        when(equipoRepository.findById("e1")).thenReturn(Optional.of(equipoDe("c")));
        when(mongoTemplate.exists(any(), eq(Equipo.class))).thenReturn(false);

        assertEquals(404, estado(() -> service.aceptar("e1", "j1", "c")));
        verify(equipoService, never()).agregarMiembro(any(), any(), any());
    }
}
