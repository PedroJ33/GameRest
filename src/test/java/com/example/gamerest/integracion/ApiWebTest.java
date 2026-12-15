package com.example.gamerest.integracion;

import com.example.gamerest.service.JwtService;
import com.example.gamerest.service.SesionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18: base de las pruebas de integración web. Cada subclase levanta con
// @WebMvcTest la capa MVC real (controladores, ManejadorErrores, validación
// y JwtAuthenticationFilter) con los servicios mockeados: no usa MongoDB ni
// Redis. JwtService y SesionService son los colaboradores del filtro.
abstract class ApiWebTest {

    static final String TOKEN = "token-de-prueba";
    static final String JUGADOR_ID = "6b20c61aa0b0c0d27b7132a4";

    @Autowired
    protected MockMvc mvc;

    @MockitoBean
    protected JwtService jwtService;

    @MockitoBean
    protected SesionService sesionService;

    // El token TOKEN es válido y su sesión sigue abierta en Redis
    protected void sesionActiva() {
        when(jwtService.validarToken(TOKEN)).thenReturn(true);
        when(jwtService.extraerJugadorId(TOKEN)).thenReturn(JUGADOR_ID);
        when(sesionService.estaActiva(TOKEN)).thenReturn(true);
    }

    // Agrega la cabecera Authorization: Bearer TOKEN
    protected static RequestPostProcessor conToken() {
        return request -> {
            request.addHeader("Authorization", "Bearer " + TOKEN);
            return request;
        };
    }

    // Respuesta de error con forma ProblemDetail (RFC 9457) y el estado dado
    protected static ResultMatcher problema(int estado) {
        return resultado -> {
            status().is(estado).match(resultado);
            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON).match(resultado);
            jsonPath("$.status").value(estado).match(resultado);
            jsonPath("$.title").isNotEmpty().match(resultado);
            jsonPath("$.detail").isNotEmpty().match(resultado);
        };
    }

    // 400 por @Valid: ProblemDetail con el mapa "errores" que incluye los campos
    protected static ResultMatcher camposInvalidos(String... campos) {
        return resultado -> {
            problema(400).match(resultado);
            jsonPath("$.detail").value("Hay campos inválidos").match(resultado);
            for (String campo : campos) {
                jsonPath("$.errores['" + campo + "']").isNotEmpty().match(resultado);
            }
        };
    }
}
