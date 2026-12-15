package com.example.gamerest.service;

import com.example.gamerest.dto.VideojuegoRequest;
import com.example.gamerest.dto.VideojuegoResponse;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.repository.VideojuegoRepository;
import org.springframework.stereotype.Service;
import java.util.Set;
import java.util.HashSet;
import java.util.Locale;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.util.List;

@Service
public class VideojuegoService {

    private final VideojuegoRepository videojuegoRepository;

    private final SteamService steamService;

    private static final Set<String> GENEROS_PERMITIDOS = Set.of(
            "DISPAROS",
            "ESTRATEGIA",
            "CARRERAS",
            "DEPORTES",
            "MOBA",
            "OTRO"
    );

    private void validarVideojuego(VideojuegoRequest request) {

        // Validar género
        String genero = request.getGenero().trim().toUpperCase(Locale.ROOT);

        if (!GENEROS_PERMITIDOS.contains(genero)) {
            throw new IllegalArgumentException(
                    "Género no permitido. Géneros disponibles: "
                            + GENEROS_PERMITIDOS
            );
        }

        // Validar que existan métricas
        if (request.getMetricasPartida() == null ||
                request.getMetricasPartida().isEmpty()) {
            throw new IllegalArgumentException(
                    "El videojuego debe definir al menos una métrica"
            );
        }

        // Validar métricas individuales
        Set<String> nombresMetricas = new HashSet<>();

        for (Videojuego.MetricaPartida metrica :
                request.getMetricasPartida()) {

            if (metrica.getNombre() == null ||
                    metrica.getNombre().isBlank()) {
                throw new IllegalArgumentException(
                        "Todas las métricas deben tener nombre"
                );
            }

            String nombre = metrica.getNombre()
                    .trim()
                    .toLowerCase(Locale.ROOT);

            if (!nombresMetricas.add(nombre)) {
                throw new IllegalArgumentException(
                        "La métrica está duplicada: " + nombre
                );
            }

            if (metrica.getTipo() == null) {
                throw new IllegalArgumentException(
                        "La métrica " + nombre + " debe tener un tipo"
                );
            }

            if (metrica.getObligatoria() == null) {
                throw new IllegalArgumentException(
                        "Debe indicar si la métrica " + nombre
                                + " es obligatoria"
                );
            }
        }

        request.setGenero(genero);
    }


    // Registrar videojuego
    public VideojuegoResponse registrar(VideojuegoRequest request) {

        validarVideojuego(request);

        if (videojuegoRepository.existsByTituloIgnoreCase(request.getTitulo())) {
            throw new ResponseStatusException(CONFLICT,
                    "Ya existe un videojuego con ese título"
            );
        }

        Videojuego videojuego = new Videojuego();

        copiarDatos(request, videojuego);

        videojuego.setActivo(true);

        Videojuego guardado = videojuegoRepository.save(videojuego);

        return convertirRespuesta(guardado);
    }

    // Consultar todos los videojuegos activos
    public List<VideojuegoResponse> listar() {

        return videojuegoRepository.findByActivoTrue()
                .stream()
                .map(this::convertirRespuesta)
                .toList();
    }

    // Consultar videojuego por ID
    public VideojuegoResponse buscarPorId(String id) {

        Videojuego videojuego = obtenerVideojuego(id);

        return convertirRespuesta(videojuego);
    }

    // Actualizar videojuego
    public VideojuegoResponse actualizar(
            String id,
            VideojuegoRequest request
    ) {
        validarVideojuego(request);

        Videojuego videojuego = obtenerVideojuego(id);

        videojuegoRepository.findByTituloIgnoreCase(request.getTitulo())
                .ifPresent(existente -> {
                    if (!existente.getId().equals(id)) {
                        throw new ResponseStatusException(CONFLICT,
                                "Ya existe otro videojuego con ese título"
                        );
                    }
                });

        copiarDatos(request, videojuego);

        Videojuego actualizado = videojuegoRepository.save(videojuego);

        return convertirRespuesta(actualizado);
    }

    // Desactivar videojuego
    public void desactivar(String id) {

        Videojuego videojuego = obtenerVideojuego(id);

        videojuego.setActivo(false);

        videojuegoRepository.save(videojuego);
    }

    // Buscar videojuego existente y activo
    private Videojuego obtenerVideojuego(String id) {

        Videojuego videojuego = videojuegoRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(NOT_FOUND,
                                "No existe el videojuego con ID: " + id
                        )
                );

        if (!Boolean.TRUE.equals(videojuego.getActivo())) {
            throw new ResponseStatusException(NOT_FOUND,
                    "El videojuego está desactivado"
            );
        }

        return videojuego;
    }

    // Copiar datos del DTO a la entidad
    private void copiarDatos(
            VideojuegoRequest request,
            Videojuego videojuego
    ) {

        videojuego.setTitulo(request.getTitulo());
        videojuego.setGenero(request.getGenero());
        videojuego.setPlataformas(request.getPlataformas());
        videojuego.setDesarrolladora(request.getDesarrolladora());
        videojuego.setFechaLanzamiento(request.getFechaLanzamiento());
        videojuego.setModos(request.getModos());
        videojuego.setAtributosEspecificos(
                request.getAtributosEspecificos()
        );
        videojuego.setMetricasPartida(request.getMetricasPartida());
        videojuego.setSteamAppId(request.getSteamAppId());
    }

    // Convertir entidad a DTO de respuesta
    private VideojuegoResponse convertirRespuesta(Videojuego videojuego) {

        return new VideojuegoResponse(
                videojuego.getId(),
                videojuego.getTitulo(),
                videojuego.getGenero(),
                videojuego.getPlataformas(),
                videojuego.getDesarrolladora(),
                videojuego.getFechaLanzamiento(),
                videojuego.getModos(),
                videojuego.getAtributosEspecificos(),
                videojuego.getMetricasPartida(),
                videojuego.getSteamAppId(),
                videojuego.getActivo()
        );
    }
    // Filtrar por género
    public List<VideojuegoResponse> filtrarPorGenero(String genero) {
        return videojuegoRepository
                .findByGeneroIgnoreCaseAndActivoTrue(genero)
                .stream()
                .map(this::convertirRespuesta)
                .toList();
    }

    // Filtrar por plataforma
    public List<VideojuegoResponse> filtrarPorPlataforma(String plataforma) {
        return videojuegoRepository
                .findByPlataformasContainingIgnoreCaseAndActivoTrue(plataforma)
                .stream()
                .map(this::convertirRespuesta)
                .toList();
    }

    // Filtrar por desarrolladora
    public List<VideojuegoResponse> filtrarPorDesarrolladora(String desarrolladora) {
        return videojuegoRepository
                .findByDesarrolladoraIgnoreCaseAndActivoTrue(desarrolladora)
                .stream()
                .map(this::convertirRespuesta)
                .toList();
    }

    public VideojuegoService(
            VideojuegoRepository videojuegoRepository,
            SteamService steamService
    ) {
        this.videojuegoRepository = videojuegoRepository;
        this.steamService = steamService;
    }

    public VideojuegoResponse importarDesdeSteam(Integer steamAppId) {

        if (videojuegoRepository.existsBySteamAppId(steamAppId)) {
            throw new ResponseStatusException(CONFLICT,
                    "Este videojuego ya fue importado desde Steam"
            );
        }

        var datosSteam = steamService.consultarVideojuego(steamAppId);

        Videojuego videojuego = steamService.convertirVideojuego(
                steamAppId,
                datosSteam
        );

        Videojuego guardado = videojuegoRepository.save(videojuego);

        return convertirRespuesta(guardado);
    }
}
