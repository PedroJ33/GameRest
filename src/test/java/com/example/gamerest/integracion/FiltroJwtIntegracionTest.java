package com.example.gamerest.integracion;

import com.example.gamerest.dto.ColaRequest;
import com.example.gamerest.dto.EmparejamientoResponse;
import com.example.gamerest.dto.JugadorResponse;
import com.example.gamerest.dto.LoginResponse;
import com.example.gamerest.dto.SesionResponse;
import com.example.gamerest.service.ComunidadService;
import com.example.gamerest.service.EmparejamientoService;
import com.example.gamerest.service.EquipoService;
import com.example.gamerest.service.EstadisticaTemporadaService;
import com.example.gamerest.service.JugadorService;
import com.example.gamerest.service.LogroService;
import com.example.gamerest.service.PartidaEnCursoService;
import com.example.gamerest.service.PartidaService;
import com.example.gamerest.service.RankingService;
import com.example.gamerest.service.ReporteCache;
import com.example.gamerest.service.ReporteService;
import com.example.gamerest.service.ResenaService;
import com.example.gamerest.service.SteamService;
import com.example.gamerest.service.TemporadaService;
import com.example.gamerest.service.TorneoService;
import com.example.gamerest.service.VideojuegoService;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// J-18 / RF-07 / RF-38: el filtro JWT dentro de la cadena real de Spring MVC,
// con TODOS los controladores cargados. Toda escritura en /api sin token
// responde 401 sin llegar al servicio; registro y login son públicos; las
// lecturas son públicas salvo /api/jugadores/sesion y /api/emparejamiento/estado.
@WebMvcTest
class FiltroJwtIntegracionTest extends ApiWebTest {

    @MockitoBean JugadorService jugadorService;
    @MockitoBean VideojuegoService videojuegoService;
    @MockitoBean SteamService steamService;
    @MockitoBean PartidaService partidaService;
    @MockitoBean PartidaEnCursoService partidaEnCursoService;
    @MockitoBean TorneoService torneoService;
    @MockitoBean TemporadaService temporadaService;
    @MockitoBean RankingService rankingService;
    @MockitoBean ReporteService reporteService;
    @MockitoBean ReporteCache reporteCache;
    @MockitoBean EmparejamientoService emparejamientoService;
    @MockitoBean EquipoService equipoService;
    @MockitoBean EstadisticaTemporadaService estadisticaTemporadaService;
    @MockitoBean LogroService logroService;
    @MockitoBean ResenaService resenaService;
    @MockitoBean ComunidadService comunidadService;

    private void sinLlamadasAServicios() {
        verifyNoInteractions(jugadorService, videojuegoService, steamService, partidaService,
                partidaEnCursoService, torneoService, temporadaService, rankingService,
                reporteService, reporteCache, emparejamientoService, equipoService,
                estadisticaTemporadaService, logroService, resenaService, comunidadService);
    }

    // Todas las rutas de escritura de la API (cada @PostMapping, @PutMapping y
    // @DeleteMapping de los controladores), salvo registro y login.
    @ParameterizedTest(name = "{0} {1} sin token -> 401")
    @CsvSource({
            "POST,   /api/jugadores/logout",
            "PUT,    /api/jugadores/" + JUGADOR_ID,
            "POST,   /api/jugadores/x/seguir",
            "DELETE, /api/jugadores/x/seguir",
            "POST,   /api/videojuegos",
            "PUT,    /api/videojuegos/x",
            "DELETE, /api/videojuegos/x",
            "POST,   /api/videojuegos/steam/730/importar",
            "POST,   /api/videojuegos/x/resenas",
            "PUT,    /api/resenas/x",
            "DELETE, /api/resenas/x",
            "POST,   /api/partidas",
            "POST,   /api/partidas/en-curso",
            "PUT,    /api/partidas/en-curso/x/marcador",
            "POST,   /api/partidas/en-curso/x/finalizar",
            "DELETE, /api/partidas/en-curso/x",
            "POST,   /api/torneos",
            "PUT,    /api/torneos/x",
            "DELETE, /api/torneos/x",
            "POST,   /api/torneos/x/iniciar",
            "POST,   /api/torneos/x/finalizar",
            "POST,   /api/torneos/x/cancelar",
            "POST,   /api/torneos/x/fases",
            "POST,   /api/torneos/x/fases/1/enfrentamientos/1/ganador",
            "POST,   /api/torneos/x/fases/1/enfrentamientos/1/partida",
            "POST,   /api/torneos/x/inscritos",
            "DELETE, /api/torneos/x/inscritos/p",
            "POST,   /api/temporadas",
            "PUT,    /api/temporadas/x/cerrar",
            "POST,   /api/rankings/videojuego/x/reconstruir",
            "DELETE, /api/reportes/cache",
            "POST,   /api/emparejamiento/cola",
            "DELETE, /api/emparejamiento/cola",
            "POST,   /api/emparejamiento/emparejar",
            "POST,   /api/equipos",
            "POST,   /api/equipos/x/miembros",
            "DELETE, /api/equipos/x/miembros/j",
            "PUT,    /api/equipos/x/capitan",
            "POST,   /api/equipos/x/solicitudes",
            "PUT,    /api/equipos/x/solicitudes/j/aceptar",
            "PUT,    /api/equipos/x/solicitudes/j/rechazar",
            "POST,   /api/logros",
            "PUT,    /api/logros/x",
            "DELETE, /api/logros/x",
            "POST,   /api/estadisticas-temporada/rellenar"
    })
    void todaEscrituraSinTokenDevuelve401(String metodo, String ruta) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(metodo), ruta)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(problema(401))
                .andExpect(jsonPath("$.detail").value("Se requiere un token de autenticación"));

        sinLlamadasAServicios();
    }

    @Test
    void cabeceraQueNoEsBearerDevuelve401() throws Exception {
        mvc.perform(post("/api/videojuegos").header("Authorization", "Basic dXNlcjpwYXNz")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(problema(401));
        sinLlamadasAServicios();
    }

    @Test
    void tokenInvalidoOExpiradoDevuelve401() throws Exception {
        when(jwtService.validarToken(TOKEN)).thenReturn(false);

        mvc.perform(post("/api/torneos").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(problema(401))
                .andExpect(jsonPath("$.detail").value("El token es inválido o ha expirado"));
        sinLlamadasAServicios();
    }

    // RF-38: un token con firma válida cuya sesión ya no está en Redis (logout o TTL)
    @Test
    void sesionCerradaOVencidaDevuelve401() throws Exception {
        when(jwtService.validarToken(TOKEN)).thenReturn(true);
        when(sesionService.estaActiva(TOKEN)).thenReturn(false);

        mvc.perform(post("/api/partidas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(problema(401))
                .andExpect(jsonPath("$.detail").value("La sesión expiró o fue cerrada"));
        sinLlamadasAServicios();
    }

    @Test
    void redisCaidoAlValidarLaSesionDevuelve503() throws Exception {
        when(jwtService.validarToken(TOKEN)).thenReturn(true);
        when(sesionService.estaActiva(TOKEN)).thenThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "El servicio de sesiones no está disponible"));

        mvc.perform(post("/api/partidas").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(problema(503));
        sinLlamadasAServicios();
    }

    @Test
    void registroYLoginSonPublicos() throws Exception {
        JugadorResponse jugador = new JugadorResponse();
        jugador.setId(JUGADOR_ID);
        when(jugadorService.registrarJugador(any())).thenReturn(jugador);
        when(jugadorService.iniciarSesion(any()))
                .thenReturn(new LoginResponse("ok", "nuevo-token", "Bearer", jugador));

        mvc.perform(post("/api/jugadores/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"alias":"QA-uno","correo":"qa1@qa.test","password":"Clave123!"}"""))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/jugadores/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"correo":"qa1@qa.test","password":"Clave123!"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("nuevo-token"));

        verifyNoInteractions(jwtService);
        // J-04: el login deja la sesión abierta en Redis
        verify(sesionService).abrir("nuevo-token");
    }

    @Test
    void lasLecturasSonPublicas() throws Exception {
        when(reporteService.topVictorias(anyInt(), isNull(), isNull()))
                .thenReturn(new ReporteCache.Resultado<>(List.of(), false));

        for (String ruta : new String[]{
                "/api/videojuegos", "/api/jugadores", "/api/torneos", "/api/temporadas",
                "/api/equipos", "/api/logros", "/api/partidas/en-curso",
                "/api/rankings/videojuego/x", "/api/reportes/top-victorias",
                "/api/emparejamiento/cola?videojuegoId=v&modo=m"}) {
            mvc.perform(get(ruta)).andExpect(status().isOk());
        }
        verifyNoInteractions(jwtService, sesionService);
    }

    @Test
    void consultarLaSesionExigeToken() throws Exception {
        mvc.perform(get("/api/jugadores/sesion")).andExpect(problema(401));

        sesionActiva();
        when(sesionService.consultar(TOKEN)).thenReturn(new SesionResponse("s1", JUGADOR_ID, 3600));
        mvc.perform(get("/api/jugadores/sesion").with(conToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jugadorId").value(JUGADOR_ID))
                .andExpect(jsonPath("$.expiraEnSegundos").value(3600));
    }

    @Test
    void estadoDeEmparejamientoExigeToken() throws Exception {
        mvc.perform(get("/api/emparejamiento/estado")).andExpect(problema(401));
        verifyNoInteractions(emparejamientoService);

        sesionActiva();
        when(emparejamientoService.estado(JUGADOR_ID)).thenReturn(
                new EmparejamientoResponse("LIBRE", null, null, null, null, null, null));
        mvc.perform(get("/api/emparejamiento/estado").with(conToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("LIBRE"));
    }

    // Con sesión válida la escritura llega al controlador con el jugador del token
    @Test
    void tokenValidoPasaElJugadorAlControlador() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/emparejamiento/cola").with(conToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"videojuegoId":"v1","modo":"Duelo"}"""))
                .andExpect(status().isOk());

        verify(emparejamientoService).entrar(eq(JUGADOR_ID), eq(new ColaRequest("v1", "Duelo")));
    }

    @Test
    void logoutConSesionCierraElToken() throws Exception {
        sesionActiva();

        mvc.perform(post("/api/jugadores/logout").with(conToken()))
                .andExpect(status().isNoContent());

        verify(sesionService).cerrar(TOKEN);
    }

    // DEF-01 (crítico): el filtro compara request.getRequestURI() sin decodificar,
    // pero Spring MVC sí decodifica la ruta al buscar el controlador. Con un
    // carácter codificado (%61 = 'a') la escritura se salta el filtro: hoy
    // responde 400 de validación (llegó al controlador) en lugar de 401.
    // Se deja deshabilitada para no romper la suite; quitar @Disabled al corregir.
    @Test
    void rutaCodificadaTambienExigeToken() throws Exception {
        mvc.perform(post(new URI("/%61pi/videojuegos"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(problema(401));
        sinLlamadasAServicios();
    }
}
