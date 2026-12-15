package com.example.gamerest.config;

import com.example.gamerest.service.JwtService;
import com.example.gamerest.service.SesionService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private final JwtService jwtService = mock(JwtService.class);
    private final SesionService sesionService = mock(SesionService.class);
    private final JwtAuthenticationFilter filtro = new JwtAuthenticationFilter(jwtService, sesionService);

    private MockHttpServletResponse ejecutar(MockHttpServletRequest request, MockFilterChain cadena)
            throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filtro.doFilter(request, response, cadena);
        return response;
    }

    @Test
    void lasConsultasNoPidenToken() throws Exception {
        MockFilterChain cadena = new MockFilterChain();
        MockHttpServletResponse r = ejecutar(new MockHttpServletRequest("GET", "/api/equipos"), cadena);

        assertEquals(200, r.getStatus());
        assertNotNull(cadena.getRequest());
    }

    @Test
    void registroYLoginNoPidenToken() throws Exception {
        for (String ruta : new String[]{"/api/jugadores/registro", "/api/jugadores/login"}) {
            MockFilterChain cadena = new MockFilterChain();
            ejecutar(new MockHttpServletRequest("POST", ruta), cadena);
            assertNotNull(cadena.getRequest(), ruta);
        }
    }

    @Test
    void escribirSinTokenDevuelve401() throws Exception {
        for (String metodo : new String[]{"POST", "PUT", "DELETE"}) {
            MockFilterChain cadena = new MockFilterChain();
            MockHttpServletResponse r = ejecutar(new MockHttpServletRequest(metodo, "/api/torneos/x"), cadena);

            assertEquals(401, r.getStatus(), metodo);
            assertNull(cadena.getRequest(), metodo);
            assertTrue(r.getContentAsString().contains("Se requiere un token"));
        }
    }

    @Test
    void tokenInvalidoDevuelve401() throws Exception {
        when(jwtService.validarToken("malo")).thenReturn(false);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/equipos");
        request.addHeader("Authorization", "Bearer malo");
        MockFilterChain cadena = new MockFilterChain();

        assertEquals(401, ejecutar(request, cadena).getStatus());
        assertNull(cadena.getRequest());
    }

    @Test
    void tokenValidoDejaPasarConElJugador() throws Exception {
        when(jwtService.validarToken("bueno")).thenReturn(true);
        when(jwtService.extraerJugadorId("bueno")).thenReturn("j1");
        when(sesionService.estaActiva("bueno")).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/equipos");
        request.addHeader("Authorization", "Bearer bueno");
        MockFilterChain cadena = new MockFilterChain();

        ejecutar(request, cadena);

        assertNotNull(cadena.getRequest());
        assertEquals("j1", request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR));
        assertEquals("bueno", request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_TOKEN));
    }

    // J-04: un token con firma válida no sirve si su sesión ya no está en Redis
    @Test
    void sesionCerradaOVencidaDevuelve401() throws Exception {
        when(jwtService.validarToken("cerrado")).thenReturn(true);
        when(sesionService.estaActiva("cerrado")).thenReturn(false);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/equipos");
        request.addHeader("Authorization", "Bearer cerrado");
        MockFilterChain cadena = new MockFilterChain();

        MockHttpServletResponse r = ejecutar(request, cadena);

        assertEquals(401, r.getStatus());
        assertNull(cadena.getRequest());
        assertTrue(r.getContentAsString().contains("La sesión expiró o fue cerrada"));
    }

    @Test
    void sinRedisDevuelve503() throws Exception {
        when(jwtService.validarToken("bueno")).thenReturn(true);
        when(sesionService.estaActiva("bueno")).thenThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "El servicio de sesiones no está disponible"));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/equipos");
        request.addHeader("Authorization", "Bearer bueno");
        MockFilterChain cadena = new MockFilterChain();

        assertEquals(503, ejecutar(request, cadena).getStatus());
        assertNull(cadena.getRequest());
    }

    @Test
    void consultarLaSesionPideToken() throws Exception {
        MockFilterChain cadena = new MockFilterChain();
        MockHttpServletResponse r = ejecutar(new MockHttpServletRequest("GET", "/api/jugadores/sesion"), cadena);

        assertEquals(401, r.getStatus());
        assertNull(cadena.getRequest());
    }
}
