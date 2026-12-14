package com.example.gamerest.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import com.example.gamerest.entity.Videojuego;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class SteamService {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public SteamService() {
        this.restClient = RestClient.builder()
                .baseUrl("https://store.steampowered.com")
                .build();

        this.objectMapper = new ObjectMapper();
    }

    public JsonNode consultarVideojuego(Integer steamAppId) {

        if (steamAppId == null || steamAppId <= 0) {
            throw new IllegalArgumentException(
                    "El identificador de Steam no es válido"
            );
        }

        String respuesta = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/appdetails")
                        .queryParam("appids", steamAppId)
                        .queryParam("l", "spanish")
                        .queryParam("cc", "co")
                        .build())
                .retrieve()
                .body(String.class);

        try {
            JsonNode raiz = objectMapper.readTree(respuesta);

            JsonNode resultado = raiz.path(
                    String.valueOf(steamAppId)
            );

            if (!resultado.path("success").asBoolean(false)) {
                throw new ResponseStatusException(NOT_FOUND,
                        "Steam no encontró información para el videojuego"
                );
            }

            return resultado.path("data");

        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(BAD_GATEWAY,
                    "No fue posible procesar la respuesta de Steam", e
            );
        }
    }
    public Videojuego convertirVideojuego(
            Integer steamAppId,
            JsonNode data
    ) {
        Videojuego videojuego = new Videojuego();

        videojuego.setSteamAppId(steamAppId);
        videojuego.setTitulo(data.path("name").asText());
        videojuego.setDesarrolladora(
                data.path("developers").isArray()
                        && !data.path("developers").isEmpty()
                        ? data.path("developers").get(0).asText()
                        : "Desarrolladora desconocida"
        );

        // Plataformas disponibles
        List<String> plataformas = new ArrayList<>();
        JsonNode platforms = data.path("platforms");

        if (platforms.path("windows").asBoolean()) {
            plataformas.add("PC");
        }
        if (platforms.path("mac").asBoolean()) {
            plataformas.add("Mac");
        }
        if (platforms.path("linux").asBoolean()) {
            plataformas.add("Linux");
        }

        videojuego.setPlataformas(plataformas);

        // Género principal
        String genero = "OTRO";
        JsonNode genres = data.path("genres");

        if (genres.isArray() && !genres.isEmpty()) {
            String generoSteam = genres.get(0)
                    .path("description").asText();

            switch (generoSteam.toLowerCase(Locale.ROOT)) {
                case "strategy" -> genero = "ESTRATEGIA";
                case "racing" -> genero = "CARRERAS";
                case "sports" -> genero = "DEPORTES";
                default -> genero = "OTRO";
            }
        }

        videojuego.setGenero(genero);

        // Fecha de lanzamiento
        String fecha = data.path("release_date")
                .path("date").asText();

        videojuego.setFechaLanzamiento(convertirFecha(fecha));

        // Steam no proporciona nuestros modos ni métricas personalizadas
        videojuego.setModos(List.of("Por definir"));
        videojuego.setAtributosEspecificos(new java.util.HashMap<>());
        videojuego.setMetricasPartida(new ArrayList<>());

        videojuego.setActivo(true);

        return videojuego;
    }

    private LocalDate convertirFecha(String fecha) {
        try {
            return LocalDate.parse(
                    fecha,
                    DateTimeFormatter.ofPattern(
                            "MMM d, yyyy",
                            Locale.ENGLISH
                    )
            );
        } catch (Exception e) {
            return null;
        }
    }
}
