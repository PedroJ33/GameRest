package com.example.gamerest.config;

import com.example.gamerest.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private final JwtService jwtService = mock(JwtService.class);
    private final JwtAuthenticationFilter filtro = new JwtAuthenticationFilter(jwtService);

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
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/equipos");
        request.addHeader("Authorization", "Bearer bueno");
        MockFilterChain cadena = new MockFilterChain();

        ejecutar(request, cadena);

        assertNotNull(cadena.getRequest());
        assertEquals("j1", request.getAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR));
    }
}
