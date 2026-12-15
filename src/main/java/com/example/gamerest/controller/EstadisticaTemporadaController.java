
package com.example.gamerest.controller;

import com.example.gamerest.dto.EstadisticaTemporadaResponse;
import com.example.gamerest.service.EstadisticaTemporadaService;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/estadisticas-temporada")
public class EstadisticaTemporadaController {

    private final EstadisticaTemporadaService estadisticaService;

    public EstadisticaTemporadaController(
            EstadisticaTemporadaService estadisticaService
    ) {
        this.estadisticaService = estadisticaService;
    }

    // Consultar estadísticas de una temporada
    @GetMapping("/temporada/{temporadaId}")
    public List<EstadisticaTemporadaResponse> listarPorTemporada(
            @PathVariable String temporadaId
    ) {
        return estadisticaService.listarPorTemporada(temporadaId);
    }

    // Consultar historial estadístico de un jugador
    @GetMapping("/jugador/{jugadorId}")
    public List<EstadisticaTemporadaResponse> listarPorJugador(
            @PathVariable String jugadorId
    ) {
        return estadisticaService.listarPorJugador(jugadorId);
    }

    // Rellena las estadísticas que falten a partir de las partidas
    // finalizadas; no modifica las que ya existen (requiere sesión)
    @PostMapping("/rellenar")
    public Map<String, Integer> rellenar() {
        return Map.of("registrosCreados", estadisticaService.rellenarFaltantes());
    }
}
