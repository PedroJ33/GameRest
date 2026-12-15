package com.example.gamerest.config;

import com.example.gamerest.service.JwtService;
import com.example.gamerest.service.SesionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.util.Set;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    // Atributo de la petición con el id del jugador autenticado
    public static final String ATRIBUTO_JUGADOR = "jugadorAutenticadoId";

    // Atributo de la petición con el token de la sesión (para cerrarla)
    public static final String ATRIBUTO_TOKEN = "tokenSesion";

    // Consultar no requiere sesión
    private static final Set<String> METODOS_DE_LECTURA = Set.of("GET", "HEAD", "OPTIONS");

    // Únicas operaciones de escritura abiertas: crear cuenta e iniciar sesión
    private static final Set<String> RUTAS_PUBLICAS = Set.of(
            "/api/jugadores/registro",
            "/api/jugadores/login"
    );

    // Consultas que sí requieren sesión: datos del propio jugador
    private static final Set<String> LECTURAS_PRIVADAS = Set.of(
            "/api/jugadores/sesion",
            "/api/emparejamiento/estado"
    );

    private final JwtService jwtService;
    private final SesionService sesionService;

    public JwtAuthenticationFilter(JwtService jwtService, SesionService sesionService) {
        this.jwtService = jwtService;
        this.sesionService = sesionService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        // Ruta decodificada y sin parámetros de ruta (como la ve Spring MVC): comparar la
        // URI cruda dejaba escribir sin sesión con caracteres codificados (/%61pi/...)
        String ruta = UrlPathHelper.defaultInstance.getPathWithinApplication(request);

        // RF-07: toda operación que modifica información requiere sesión
        boolean requiereAutenticacion =
                (ruta.startsWith("/api/")
                        && !METODOS_DE_LECTURA.contains(request.getMethod())
                        && !RUTAS_PUBLICAS.contains(ruta))
                        || LECTURAS_PRIVADAS.contains(ruta);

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

        // J-04: la sesión debe seguir activa en Redis (no cerrada ni vencida)
        try {
            if (!sesionService.estaActiva(token)) {
                rechazar(response, "La sesión expiró o fue cerrada");
                return;
            }
        } catch (ResponseStatusException e) {
            escribir(response, e.getStatusCode().value(), "Service Unavailable", e.getReason());
            return;
        }

        // Guardar la identidad autenticada para el controlador
        request.setAttribute(ATRIBUTO_JUGADOR, jwtService.extraerJugadorId(token));
        request.setAttribute(ATRIBUTO_TOKEN, token);

        filterChain.doFilter(request, response);
    }

    // Misma forma de error que el resto de la API (ProblemDetail)
    private void rechazar(HttpServletResponse response, String detalle)
            throws IOException {
        escribir(response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized", detalle);
    }

    private void escribir(HttpServletResponse response, int estado, String titulo, String detalle)
            throws IOException {
        response.setStatus(estado);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(
                "{\"type\":\"about:blank\",\"title\":\"" + titulo + "\","
                        + "\"status\":" + estado + ",\"detail\":\"" + detalle + "\"}"
        );
    }
}
