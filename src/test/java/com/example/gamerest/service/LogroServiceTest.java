package com.example.gamerest.service;

import com.example.gamerest.dto.LogroRequest;
import com.example.gamerest.dto.LogroResponse;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.entity.Logro;
import com.example.gamerest.repository.LogroRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LogroServiceTest {

    private final LogroRepository logroRepository = mock(LogroRepository.class);
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final LogroService service = new LogroService(logroRepository, mongoTemplate);

    private LogroRequest request(String nombre) {
        LogroRequest r = new LogroRequest();
        r.setNombre(nombre);
        r.setDescripcion("Completar 100 partidas.");
        r.setCondicion(new Logro.Condicion(Logro.TipoCondicion.PARTIDAS_JUGADAS, 100));
        r.setPuntos(50);
        return r;
    }

    private Logro logro(String id) {
        return new Logro(id, "Veterano", "Completar 100 partidas.",
                new Logro.Condicion(Logro.TipoCondicion.PARTIDAS_JUGADAS, 100), 50);
    }

    @Test
    void crearGuardaElLogroSinEspaciosSobrantes() {
        when(logroRepository.save(any(Logro.class))).thenAnswer(i -> {
            Logro l = i.getArgument(0);
            l.setId("l1");
            return l;
        });

        LogroResponse r = service.crear(request("  Veterano "));

        assertEquals("l1", r.id());
        assertEquals("Veterano", r.nombre());
        assertEquals(Logro.TipoCondicion.PARTIDAS_JUGADAS, r.condicion().getTipo());
        assertEquals(100, r.condicion().getValorObjetivo());
        assertEquals(50, r.puntos());
    }

    @Test
    void crearConNombreRepetidoDevuelve409() {
        when(logroRepository.save(any(Logro.class)))
                .thenThrow(new DuplicateKeyException("E11000"));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.crear(request("veterano")));
        assertEquals(409, e.getStatusCode().value());
    }

    @Test
    void buscarInexistenteDevuelve404() {
        when(logroRepository.findById("nope")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.buscarPorId("nope"));
        assertEquals(404, e.getStatusCode().value());
    }

    @Test
    void actualizarReemplazaLosDatosEditables() {
        when(logroRepository.findById("l1")).thenReturn(Optional.of(logro("l1")));
        when(logroRepository.save(any(Logro.class))).thenAnswer(i -> i.getArgument(0));

        LogroRequest cambio = request("Imparable");
        cambio.setCondicion(new Logro.Condicion(Logro.TipoCondicion.VICTORIAS, 50));
        cambio.setPuntos(80);

        LogroResponse r = service.actualizar("l1", cambio);

        assertEquals("l1", r.id());
        assertEquals("Imparable", r.nombre());
        assertEquals(Logro.TipoCondicion.VICTORIAS, r.condicion().getTipo());
        assertEquals(80, r.puntos());
    }

    @Test
    void actualizarInexistenteDevuelve404YNoGuarda() {
        when(logroRepository.findById("nope")).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class,
                () -> service.actualizar("nope", request("X")));
        verify(logroRepository, never()).save(any());
    }

    @Test
    void eliminarBorraDelCatalogoYDeLosJugadores() {
        when(logroRepository.findById("l1")).thenReturn(Optional.of(logro("l1")));

        service.eliminar("l1");

        verify(logroRepository).deleteById("l1");
        verify(mongoTemplate).updateMulti(any(Query.class), any(Update.class), eq(Jugador.class));
    }

    @Test
    void eliminarInexistenteDevuelve404YNoTocaJugadores() {
        when(logroRepository.findById("nope")).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () -> service.eliminar("nope"));
        verify(logroRepository, never()).deleteById(any());
        verify(mongoTemplate, never()).updateMulti(any(Query.class), any(Update.class), eq(Jugador.class));
    }
}
