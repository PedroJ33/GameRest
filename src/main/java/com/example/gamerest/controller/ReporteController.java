package com.example.gamerest.controller;

import com.example.gamerest.dto.PartidaResponse;
import com.example.gamerest.dto.ReporteResponse;
import com.example.gamerest.service.ReporteCache;
import com.example.gamerest.service.ReporteService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

// J-07 a J-15 / RF-41 a RF-49: reportes. Cada respuesta indica en la cabecera
// X-Cache si vino de Redis (HIT) o se calculó en MongoDB (MISS) (J-06).
// RF-47 está en EvolucionController y RF-48 en TorneoController (D-06).
@RestController
@RequestMapping("/api/reportes")
public class ReporteController {

    static final String CABECERA_CACHE = "X-Cache";

    private final ReporteService servicio;
    private final ReporteCache cache;

    public ReporteController(ReporteService servicio, ReporteCache cache) {
        this.servicio = servicio;
        this.cache = cache;
    }

    static <T> ResponseEntity<T> responder(ReporteCache.Resultado<T> resultado) {
        return ResponseEntity.ok()
                .header(CABECERA_CACHE, resultado.desdeCache() ? "HIT" : "MISS")
                .body(resultado.valor());
    }

    // RF-41
    @GetMapping("/top-victorias")
    public ResponseEntity<List<ReporteResponse.TopVictorias>> topVictorias(
            @RequestParam(defaultValue = "10") int limite,
            @RequestParam(required = false) String videojuego,
            @RequestParam(required = false) String temporada) {
        return responder(servicio.topVictorias(limite, videojuego, temporada));
    }

    // RF-42
    @GetMapping("/juegos-populares")
    public ResponseEntity<List<ReporteResponse.JuegoPopular>> juegosPopulares(
            @RequestParam(defaultValue = "10") int limite,
            @RequestParam(required = false) String temporada) {
        return responder(servicio.juegosPopulares(limite, temporada));
    }

    // RF-43
    @GetMapping("/rendimiento-temporada")
    public ResponseEntity<List<ReporteResponse.RendimientoTemporada>> rendimientoTemporada(
            @RequestParam(required = false) String temporada,
            @RequestParam(defaultValue = "jugador") String tipo,
            @RequestParam(required = false) String videojuego) {
        return responder(servicio.rendimientoTemporada(temporada, tipo, videojuego));
    }

    // RF-44
    @GetMapping("/mejores-equipos")
    public ResponseEntity<List<ReporteResponse.MejorEquipo>> mejoresEquipos(
            @RequestParam(defaultValue = "10") int limite,
            @RequestParam(required = false) String videojuego,
            @RequestParam(required = false) String temporada) {
        return responder(servicio.mejoresEquipos(limite, videojuego, temporada));
    }

    // RF-45
    @GetMapping("/estadisticas-genero")
    public ResponseEntity<List<ReporteResponse.EstadisticaGenero>> estadisticasGenero(
            @RequestParam(required = false) String temporada) {
        return responder(servicio.estadisticasGenero(temporada));
    }

    // RF-46: fechas en formato yyyy-MM-dd; hasta es inclusivo
    @GetMapping("/partidas")
    public ResponseEntity<ReporteResponse.Pagina<PartidaResponse>> partidas(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) String videojuego,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamano) {
        return responder(servicio.partidasEntreFechas(desde, hasta, videojuego, pagina, tamano));
    }

    // RF-49: criterio = pais, plataforma, genero, nivel o habilidad
    @GetMapping("/clasificador-jugadores")
    public ResponseEntity<List<ReporteResponse.GrupoJugadores>> clasificadorJugadores(
            @RequestParam String criterio) {
        return responder(servicio.clasificadorJugadores(criterio));
    }

    // Vaciar la caché de reportes (requiere sesión)
    @DeleteMapping("/cache")
    public Map<String, Long> vaciarCache() {
        return Map.of("reportesBorrados", cache.invalidarTodo());
    }
}
