package com.example.gamerest.controller;

import com.example.gamerest.config.JwtAuthenticationFilter;
import com.example.gamerest.dto.ColaRequest;
import com.example.gamerest.dto.EmparejamientoResponse;
import com.example.gamerest.service.EmparejamientoService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// J-05 / RF-39: cola de emparejamiento. El jugador es siempre el de la sesión.
@RestController
@RequestMapping("/api/emparejamiento")
public class EmparejamientoController {

    private final EmparejamientoService servicio;

    public EmparejamientoController(EmparejamientoService servicio) {
        this.servicio = servicio;
    }

    // Entrar a la cola; si hay rivales parejos, devuelve la partida creada
    @PostMapping("/cola")
    public EmparejamientoResponse entrar(@Valid @RequestBody ColaRequest request, HttpServletRequest http) {
        return servicio.entrar(jugador(http), request);
    }

    // Salir de la cola
    @DeleteMapping("/cola")
    public ResponseEntity<Void> salir(HttpServletRequest http) {
        servicio.salir(jugador(http));
        return ResponseEntity.noContent().build();
    }

    // Estado del jugador de la sesión (requiere sesión)
    @GetMapping("/estado")
    public EmparejamientoResponse estado(HttpServletRequest http) {
        return servicio.estado(jugador(http));
    }

    // Jugadores esperando en una cola
    @GetMapping("/cola")
    public List<EmparejamientoResponse.EnEspera> listar(
            @RequestParam String videojuegoId, @RequestParam String modo) {
        return servicio.listar(videojuegoId, modo);
    }

    // Formar todas las partidas posibles con quienes esperan
    @PostMapping("/emparejar")
    public EmparejamientoResponse.Ronda emparejar(@Valid @RequestBody ColaRequest request) {
        return servicio.emparejar(request);
    }

    private String jugador(HttpServletRequest http) {
        return (String) http.getAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR);
    }
}
