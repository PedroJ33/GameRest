package com.example.gamerest.service;

import com.example.gamerest.service.EmparejamientoService.Candidato;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Algoritmo de emparejamiento (J-05): grupos parejos por puntaje de habilidad
class EmparejamientoServiceTest {

    private static List<String> ids(List<Candidato> grupo) {
        return grupo.stream().map(Candidato::jugadorId).toList();
    }

    private final List<Candidato> cola = List.of(
            new Candidato("a", 100), new Candidato("b", 130), new Candidato("c", 160),
            new Candidato("d", 500), new Candidato("e", 900));

    @Test
    void eligeElRivalMasCercanoDentroDelRango() {
        Optional<List<Candidato>> grupo = EmparejamientoService.mejorGrupoCon(cola, "c", 2, 100);
        assertEquals(List.of("b", "c"), ids(grupo.orElseThrow()));
    }

    @Test
    void sinRivalDentroDelRangoSigueEsperando() {
        assertTrue(EmparejamientoService.mejorGrupoCon(cola, "d", 2, 100).isEmpty());
        assertTrue(EmparejamientoService.mejorGrupoCon(cola, "e", 2, 100).isEmpty());
    }

    @Test
    void gruposDeMasDeDosJugadores() {
        assertEquals(List.of("a", "b", "c"),
                ids(EmparejamientoService.mejorGrupoCon(cola, "a", 3, 100).orElseThrow()));
        assertTrue(EmparejamientoService.mejorGrupoCon(cola, "a", 3, 50).isEmpty());
    }

    @Test
    void conPocosJugadoresNoHayGrupo() {
        assertTrue(EmparejamientoService.mejorGrupoCon(List.of(new Candidato("a", 1)), "a", 2, 100).isEmpty());
    }

    @Test
    void formarGruposNoRepiteJugadoresYDejaEsperandoAlQueNoEncaja() {
        List<List<Candidato>> grupos = EmparejamientoService.formarGrupos(cola, 2, 100);

        assertEquals(1, grupos.size());
        assertEquals(List.of("a", "b"), ids(grupos.get(0)));
    }

    @Test
    void formarGruposOrdenaPorPuntaje() {
        List<Candidato> desordenada = List.of(
                new Candidato("x", 950), new Candidato("y", 10), new Candidato("z", 900), new Candidato("w", 40));

        List<List<Candidato>> grupos = EmparejamientoService.formarGrupos(desordenada, 2, 100);

        assertEquals(List.of(List.of("y", "w"), List.of("z", "x")), grupos.stream().map(EmparejamientoServiceTest::ids).toList());
    }
}
