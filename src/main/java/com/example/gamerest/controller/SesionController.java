package com.example.gamerest.controller;

import com.example.gamerest.config.JwtAuthenticationFilter;
import com.example.gamerest.dto.SesionResponse;
import com.example.gamerest.service.SesionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// J-04 / RF-38: consultar y cerrar la sesión activa.
// Ambas rutas pasan por JwtAuthenticationFilter, que ya comprobó el token
// y que la sesión siga en Redis.
@RestController
@RequestMapping("/api/jugadores")
public class SesionController {

    private final SesionService sesionService;

    public SesionController(SesionService sesionService) {
        this.sesionService = sesionService;
    }

    // Sesión actual y segundos que le quedan antes de expirar
    @GetMapping("/sesion")
    public SesionResponse consultar(HttpServletRequest request) {
        return sesionService.consultar(token(request));
    }

    // Cerrar sesión: borra la clave en Redis y el token deja de ser aceptado
    @PostMapping("/logout")
    public ResponseEntity<Void> cerrar(HttpServletRequest request) {
        sesionService.cerrar(token(request));
        return ResponseEntity.noContent().build();
    }

    private String token(HttpServletRequest request) {
        return (String) request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_TOKEN);
    }
}
