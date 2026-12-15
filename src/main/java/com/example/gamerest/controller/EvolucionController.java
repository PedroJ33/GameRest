package com.example.gamerest.controller;

import com.example.gamerest.dto.ReporteResponse;
import com.example.gamerest.service.ReporteService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// J-13 / RF-47: evolución de un jugador por temporada
@RestController
@RequestMapping("/api/jugadores")
public class EvolucionController {

    private final ReporteService servicio;

    public EvolucionController(ReporteService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/{id}/evolucion")
    public ResponseEntity<ReporteResponse.Evolucion> evolucion(
            @PathVariable String id,
            @RequestParam(required = false) String videojuego) {
        return ReporteController.responder(servicio.evolucionJugador(id, videojuego));
    }
}
