package com.example.gamerest.config;

import com.example.gamerest.service.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.Set;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    // Atributo de la petición con el id del jugador autenticado
    public static final String ATRIBUTO_JUGADOR = "jugadorAutenticadoId";

    // Consultar no requiere sesión
    private static final Set<String> METODOS_DE_LECTURA = Set.of("GET", "HEAD", "OPTIONS");

    // Únicas operaciones de escritura abiertas: crear cuenta e iniciar sesión
    private static final Set<String> RUTAS_PUBLICAS = Set.of(
            "/api/jugadores/registro",
            "/api/jugadores/login"
    );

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

        // RF-07: toda operación que modifica información requiere sesión
        boolean requiereAutenticacion =
                ruta.startsWith("/api/")
                        && !METODOS_DE_LECTURA.contains(request.getMethod())
                        && !RUTAS_PUBLICAS.contains(ruta);

        if (!requiereAutenticacion) {
            filterChain.doFilter(request, response);
            return;
        }

        String encabezado = request.getHeader("Authorization");

        if (encabezado == null || !encabezado.startsWith("Bearer ")) {
            rechazar(response, "Se requiere un token de autenticación");
            return;
        }

        String token = encabezado.substring(7);

        if (!jwtService.validarToken(token)) {
            rechazar(response, "El token es inválido o ha expirado");
            return;
        }

        // Guardar la identidad autenticada para el controlador
        request.setAttribute(ATRIBUTO_JUGADOR, jwtService.extraerJugadorId(token));

        filterChain.doFilter(request, response);
    }

    // Misma forma de error que el resto de la API (ProblemDetail)
    private void rechazar(HttpServletResponse response, String detalle)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(
                "{\"type\":\"about:blank\",\"title\":\"Unauthorized\","
                        + "\"status\":401,\"detail\":\"" + detalle + "\"}"
        );
    }
}
