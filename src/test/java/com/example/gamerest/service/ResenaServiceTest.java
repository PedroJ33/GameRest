package com.example.gamerest.service;

import com.example.gamerest.dto.ResenaRequest;
import com.example.gamerest.entity.Resena;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.ResenaRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResenaServiceTest {

    private final ResenaRepository resenaRepository = mock(ResenaRepository.class);
    private final VideojuegoRepository videojuegoRepository = mock(VideojuegoRepository.class);
    private final JugadorRepository jugadorRepository = mock(JugadorRepository.class);
    private final ResenaService service = new ResenaService(
            resenaRepository, videojuegoRepository, jugadorRepository,
            mock(MongoTemplate.class));

    private ResenaRequest request(int calificacion) {
        ResenaRequest r = new ResenaRequest();
        r.setCalificacion(calificacion);
        r.setComentario(" Buen juego ");
        return r;
    }

    private void videojuego(boolean activo) {
        Videojuego v = new Videojuego();
        v.setActivo(activo);
        when(videojuegoRepository.findById("v1")).thenReturn(Optional.of(v));
    }

    @Test
    void creaReseñaConElAutorAutenticado() {
        videojuego(true);
        when(jugadorRepository.existsById("j1")).thenReturn(true);
        when(resenaRepository.save(any(Resena.class))).thenAnswer(i -> i.getArgument(0));

        var respuesta = service.crear("v1", "j1", request(5));

        assertEquals("j1", respuesta.jugadorId());
        assertEquals("v1", respuesta.videojuegoId());
        assertEquals("Buen juego", respuesta.comentario());
    }

    @Test
    void segundaReseñaDelMismoJugadorEs409() {
        videojuego(true);
        when(jugadorRepository.existsById("j1")).thenReturn(true);
        when(resenaRepository.save(any(Resena.class)))
                .thenThrow(new DuplicateKeyException("dup"));

        var e = assertThrows(ResponseStatusException.class,
                () -> service.crear("v1", "j1", request(3)));
        assertEquals(409, e.getStatusCode().value());
    }

    @Test
    void videojuegoDesactivadoNoRecibeReseñas() {
        videojuego(false);

        assertThrows(IllegalArgumentException.class,
                () -> service.crear("v1", "j1", request(3)));
        verify(resenaRepository, never()).save(any());
    }

    @Test
    void soloElAutorEditaOElimina() {
        Resena ajena = new Resena("r1", "otro", "v1", 4, "x", null);
        when(resenaRepository.findById("r1")).thenReturn(Optional.of(ajena));

        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.actualizar("r1", "j1", request(1)))
                .getStatusCode().value());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.eliminar("r1", "j1"))
                .getStatusCode().value());
        verify(resenaRepository, never()).save(any());
        verify(resenaRepository, never()).delete(any());
    }

    @Test
    void ordenInvalidoEsRechazado() {
        assertThrows(IllegalArgumentException.class,
                () -> service.listarPorVideojuego("v1", "popularidad"));
    }
}
