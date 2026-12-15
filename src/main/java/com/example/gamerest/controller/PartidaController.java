
package com.example.gamerest.controller;

import com.example.gamerest.dto.PartidaRequest;
import com.example.gamerest.dto.PartidaResponse;
import com.example.gamerest.service.PartidaService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/partidas")
public class PartidaController {

    private final PartidaService partidaService;

    public PartidaController(PartidaService partidaService) {
        this.partidaService = partidaService;
    }

    // Registrar una partida
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PartidaResponse crearPartida(
            @Valid @RequestBody PartidaRequest request
    ) {
        return partidaService.crearPartida(request);
    }

    // Consultar historial de partidas de un jugador
    @GetMapping("/jugador/{jugadorId}/historial")
    public Page<PartidaResponse> historialJugador(
            @PathVariable String jugadorId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "10") int tamano
    ) {
        return partidaService.historialJugador(
                jugadorId,
                pagina,
                tamano
        );
    }

    @GetMapping("/jugador/{jugadorId}/videojuego/{videojuegoId}/historial")
    public ResponseEntity<Page<PartidaResponse>> historialJugadorPorVideojuego(
            @PathVariable String jugadorId,
            @PathVariable String videojuegoId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "10") int tamano
    ) {
        return ResponseEntity.ok(
                partidaService.historialJugadorPorVideojuego(
                        jugadorId,
                        videojuegoId,
                        pagina,
                        tamano
                )
        );
    }

    @GetMapping("/equipo/{equipoId}/historial")
    public ResponseEntity<Page<PartidaResponse>> historialEquipo(
            @PathVariable String equipoId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "10") int tamano
    ) {
        return ResponseEntity.ok(
                partidaService.historialEquipo(
                        equipoId,
                        pagina,
                        tamano
                )
        );
    }
    @GetMapping("/equipo/{equipoId}/videojuego/{videojuegoId}/historial")
    public ResponseEntity<Page<PartidaResponse>> historialEquipoPorVideojuego(
            @PathVariable String equipoId,
            @PathVariable String videojuegoId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "10") int tamano
    ) {
        return ResponseEntity.ok(
                partidaService.historialEquipoPorVideojuego(
                        equipoId,
                        videojuegoId,
                        pagina,
                        tamano
                )
        );
    }
    @GetMapping("/videojuego/{videojuegoId}/historial")
    public ResponseEntity<Page<PartidaResponse>> historialVideojuego(
            @PathVariable String videojuegoId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "10") int tamano
    ) {
        return ResponseEntity.ok(
                partidaService.historialVideojuego(
                        videojuegoId,
                        pagina,
                        tamano
                )
        );
    }
}

