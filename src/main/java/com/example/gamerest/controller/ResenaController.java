package com.example.gamerest.controller;

import com.example.gamerest.config.JwtAuthenticationFilter;
import com.example.gamerest.dto.ResenaRequest;
import com.example.gamerest.dto.ResenaResponse;
import com.example.gamerest.dto.ResenasVideojuegoResponse;
import com.example.gamerest.service.ResenaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

// Reseñas de videojuegos (RF-34, RF-35). El autor es siempre el jugador
// autenticado.
@RestController
@RequestMapping("/api")
public class ResenaController {

    private final ResenaService resenaService;

    public ResenaController(ResenaService resenaService) {
        this.resenaService = resenaService;
    }

    @PostMapping("/videojuegos/{videojuegoId}/resenas")
    @ResponseStatus(HttpStatus.CREATED)
    public ResenaResponse crear(
            @PathVariable String videojuegoId,
            @Valid @RequestBody ResenaRequest request,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        return resenaService.crear(videojuegoId, jugadorAutenticadoId, request);
    }

    // orden = fecha (por defecto) | calificacion
    @GetMapping("/videojuegos/{videojuegoId}/resenas")
    public ResenasVideojuegoResponse listar(
            @PathVariable String videojuegoId,
            @RequestParam(required = false) String orden
    ) {
        return resenaService.listarPorVideojuego(videojuegoId, orden);
    }

    @PutMapping("/resenas/{id}")
    public ResenaResponse actualizar(
            @PathVariable String id,
            @Valid @RequestBody ResenaRequest request,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        return resenaService.actualizar(id, jugadorAutenticadoId, request);
    }

    @DeleteMapping("/resenas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(
            @PathVariable String id,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        resenaService.eliminar(id, jugadorAutenticadoId);
    }
}
