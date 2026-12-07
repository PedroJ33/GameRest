package com.example.gamerest.config;

import com.example.gamerest.service.JwtService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String ruta = request.getRequestURI();

        // Proteger la actualización del perfil
        boolean requiereAutenticacion =
                request.getMethod().equals("PUT")
                        && ruta.matches("^/api/jugadores/[^/]+$");

        if (!requiereAutenticacion) {
            filterChain.doFilter(request, response);
            return;
        }

        String encabezado = request.getHeader("Authorization");

        if (encabezado == null || !encabezado.startsWith("Bearer ")) {
            response.sendError(
                    HttpServletResponse.SC_UNAUTHORIZED,
                    "Se requiere un token de autenticación"
            );
            return;
        }

        String token = encabezado.substring(7);

        if (!jwtService.validarToken(token)) {
            response.sendError(
                    HttpServletResponse.SC_UNAUTHORIZED,
                    "El token es inválido o ha expirado"
            );
            return;
        }

        String jugadorId = jwtService.extraerJugadorId(token);

        // Guardar la identidad autenticada para el controlador
        request.setAttribute("jugadorAutenticadoId", jugadorId);

        filterChain.doFilter(request, response);
    }
}
