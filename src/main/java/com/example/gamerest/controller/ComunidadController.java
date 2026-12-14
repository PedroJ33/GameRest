package com.example.gamerest.controller;

import com.example.gamerest.config.JwtAuthenticationFilter;
import com.example.gamerest.dto.JugadorResponse;
import com.example.gamerest.entity.Equipo;
import com.example.gamerest.service.ComunidadService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Seguimiento entre jugadores (RF-32) y solicitudes de ingreso (RF-33)
@RestController
@RequestMapping("/api")
public class ComunidadController {

    private final ComunidadService comunidadService;

    public ComunidadController(ComunidadService comunidadService) {
        this.comunidadService = comunidadService;
    }

    // El jugador autenticado sigue al jugador {id}
    @PostMapping("/jugadores/{id}/seguir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void seguir(
            @PathVariable String id,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        comunidadService.seguir(jugadorAutenticadoId, id);
    }

    @DeleteMapping("/jugadores/{id}/seguir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dejarDeSeguir(
            @PathVariable String id,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        comunidadService.dejarDeSeguir(jugadorAutenticadoId, id);
    }

    @GetMapping("/jugadores/{id}/siguiendo")
    public List<JugadorResponse> siguiendo(@PathVariable String id) {
        return comunidadService.siguiendo(id);
    }

    @GetMapping("/jugadores/{id}/seguidores")
    public List<JugadorResponse> seguidores(@PathVariable String id) {
        return comunidadService.seguidores(id);
    }

    // El jugador autenticado pide unirse al equipo
    @PostMapping("/equipos/{equipoId}/solicitudes")
    @ResponseStatus(HttpStatus.CREATED)
    public Equipo.Solicitud solicitarIngreso(
            @PathVariable String equipoId,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        return comunidadService.solicitarIngreso(equipoId, jugadorAutenticadoId);
    }

    @GetMapping("/equipos/{equipoId}/solicitudes")
    public List<Equipo.Solicitud> listarPendientes(@PathVariable String equipoId) {
        return comunidadService.listarPendientes(equipoId);
    }

    @PutMapping("/equipos/{equipoId}/solicitudes/{jugadorId}/aceptar")
    public Equipo.Solicitud aceptar(
            @PathVariable String equipoId,
            @PathVariable String jugadorId,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        return comunidadService.aceptar(equipoId, jugadorId, jugadorAutenticadoId);
    }

    @PutMapping("/equipos/{equipoId}/solicitudes/{jugadorId}/rechazar")
    public Equipo.Solicitud rechazar(
            @PathVariable String equipoId,
            @PathVariable String jugadorId,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        return comunidadService.rechazar(equipoId, jugadorId, jugadorAutenticadoId);
    }
}
