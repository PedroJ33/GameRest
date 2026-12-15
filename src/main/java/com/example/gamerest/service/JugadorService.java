package com.example.gamerest.service;

import com.example.gamerest.dto.JugadorRequest;
import com.example.gamerest.dto.JugadorResponse;
import com.example.gamerest.dto.LoginRequest;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.service.JwtService;
import com.example.gamerest.dto.LoginResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;

@Service
public class JugadorService {

    private final JugadorRepository jugadorRepository;
    private final JwtService jwtService;
    private final LogroService logroService;
    private final MongoTemplate mongoTemplate;
    private final ReporteCache reporteCache;
    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    public JugadorService(
            JugadorRepository jugadorRepository,
            JwtService jwtService,
            LogroService logroService,
            MongoTemplate mongoTemplate,
            ReporteCache reporteCache) {

        this.jugadorRepository = jugadorRepository;
        this.jwtService = jwtService;
        this.logroService = logroService;
        this.mongoTemplate = mongoTemplate;
        this.reporteCache = reporteCache;
    }

    // Registrar un jugador
    public JugadorResponse registrarJugador(JugadorRequest request) {

        // Validar alias duplicado
        if (jugadorRepository.existsByAliasIgnoreCase(request.getAlias())) {
            throw new ResponseStatusException(CONFLICT, "El alias ya está registrado");
        }

        // Validar correo duplicado
        if (jugadorRepository.existsByCorreoIgnoreCase(request.getCorreo())) {
            throw new ResponseStatusException(CONFLICT, "El correo ya está registrado");
        }

        // Crear jugador
        Jugador jugador = new Jugador();

        jugador.setAlias(request.getAlias());
        jugador.setCorreo(request.getCorreo());

        // Cifrar contraseña
        jugador.setPasswordHash(
                passwordEncoder.encode(request.getPassword())
        );

        jugador.setPais(request.getPais());

        // Fecha automática
        jugador.setFechaRegistro(LocalDateTime.now());

        // Inicializar listas
        jugador.setPlataformas(
                request.getPlataformas() != null
                        ? request.getPlataformas()
                        : new ArrayList<>()
        );

        jugador.setGenerosFavoritos(
                request.getGenerosFavoritos() != null
                        ? request.getGenerosFavoritos()
                        : new ArrayList<>()
        );

        // Estadísticas iniciales
        jugador.setEstadisticas(new Jugador.Estadisticas());

        // Inicializar logros y seguidores
        jugador.setLogros(new ArrayList<>());
        jugador.setSiguiendo(new ArrayList<>());

        // Guardar en MongoDB
        Jugador jugadorGuardado = jugadorRepository.save(jugador);

        return convertirAResponse(jugadorGuardado);
    }

    // Convertir entidad a DTO de respuesta
    JugadorResponse convertirAResponse(Jugador jugador) {

        return new JugadorResponse(
                jugador.getId(),
                jugador.getAlias(),
                jugador.getCorreo(),
                jugador.getPais(),
                jugador.getFechaRegistro(),
                jugador.getPlataformas(),
                jugador.getGenerosFavoritos(),
                jugador.getEstadisticas(),
                jugador.getLogros()
        );
    }


    // Consultar perfil de un jugador por ID
    public JugadorResponse buscarPorId(String id) {

        Jugador jugador = jugadorRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(NOT_FOUND, "Jugador no encontrado"));

        return convertirAResponse(jugador);
    }

    // Listar todos los jugadores
    public java.util.List<JugadorResponse> listarJugadores() {

        return jugadorRepository.findAll()
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    // Buscar jugadores por alias
    public java.util.List<JugadorResponse> buscarPorAlias(String alias) {

        return jugadorRepository
                .findByAliasContainingIgnoreCase(alias)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    // Filtrar jugadores por país
    public java.util.List<JugadorResponse> buscarPorPais(String pais) {

        return jugadorRepository.findByPaisIgnoreCase(pais)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    // Filtrar jugadores por plataforma
    public java.util.List<JugadorResponse> buscarPorPlataforma(
            String plataforma) {

        return jugadorRepository
                .findByPlataformasContainingIgnoreCase(plataforma)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    // Filtrar jugadores por género favorito
    public java.util.List<JugadorResponse> buscarPorGenero(String genero) {

        return jugadorRepository
                .findByGenerosFavoritosContainingIgnoreCase(genero)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }

    // Filtrar jugadores por nivel
    public java.util.List<JugadorResponse> buscarPorNivel(Integer nivel) {

        return jugadorRepository.findByEstadisticas_Nivel(nivel)
                .stream()
                .map(this::convertirAResponse)
                .toList();
    }


    // Actualizar perfil de jugador
    public JugadorResponse actualizarPerfil(
            String id,
            com.example.gamerest.dto.JugadorUpdateRequest request) {

        Jugador jugador = jugadorRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(NOT_FOUND, "Jugador no encontrado"));

        // Validar alias si fue cambiado
        if (!jugador.getAlias().equalsIgnoreCase(request.getAlias())
                && jugadorRepository.existsByAliasIgnoreCase(request.getAlias())) {
            throw new ResponseStatusException(CONFLICT, "El alias ya está registrado");
        }

        // Validar correo si fue cambiado
        if (!jugador.getCorreo().equalsIgnoreCase(request.getCorreo())
                && jugadorRepository.existsByCorreoIgnoreCase(request.getCorreo())) {
            throw new ResponseStatusException(CONFLICT, "El correo ya está registrado");
        }

        // Actualizar contraseña solamente si se proporciona
        if (request.getPassword() != null
                && !request.getPassword().isBlank()) {

            jugador.setPasswordHash(
                    passwordEncoder.encode(request.getPassword())
            );
        }

        jugador.setAlias(request.getAlias());
        jugador.setCorreo(request.getCorreo());
        jugador.setPais(request.getPais());
        jugador.setPlataformas(request.getPlataformas() != null
                ? request.getPlataformas()
                : new ArrayList<>());

        jugador.setGenerosFavoritos(request.getGenerosFavoritos() != null
                ? request.getGenerosFavoritos()
                : new ArrayList<>());

        Jugador actualizado = jugadorRepository.save(jugador);

        return convertirAResponse(actualizado);
    }


    // Validar credenciales e iniciar sesión
    public LoginResponse iniciarSesion(LoginRequest request) {

        Jugador jugador = jugadorRepository
                .findByCorreoIgnoreCase(request.getCorreo())
                .orElseThrow(() ->
                        new ResponseStatusException(UNAUTHORIZED, "Credenciales incorrectas"));

        if (!passwordEncoder.matches(
                request.getPassword(),
                jugador.getPasswordHash())) {

            throw new ResponseStatusException(UNAUTHORIZED, "Credenciales incorrectas");
        }

        // Generar token JWT
        String token = jwtService.generarToken(
                jugador.getId(),
                jugador.getCorreo()
        );

        return new LoginResponse(
                "Inicio de sesión exitoso",
                token,
                "Bearer",
                convertirAResponse(jugador)
        );
    }




    // Actualiza las estadísticas globales tras una partida finalizada
    // (RF-09) y evalúa logros (RF-30). Es una sola actualización atómica
    // sobre estadisticas.*: no relee ni reescribe el documento, así que
    // no pisa logros ni otros cambios concurrentes. Victoria suma 10 al
    // puntaje, derrota resta 10 (mínimo 0) y empate no lo cambia; el nivel
    // sube 1 por cada 100 puntos.
    public void actualizarEstadisticasPartida(
            String jugadorId,
            String resultado,
            Double horasJugadas) {

        boolean victoria = "VICTORIA".equalsIgnoreCase(resultado);
        boolean derrota = "DERROTA".equalsIgnoreCase(resultado);
        int deltaPuntaje = victoria ? 10 : derrota ? -10 : 0;
        double horas = horasJugadas != null && horasJugadas > 0 ? horasJugadas : 0;

        List<Document> pipeline = List.of(
                new Document("$set", new Document()
                        .append("estadisticas.partidas_jugadas", sumar("partidas_jugadas", 1))
                        .append("estadisticas.victorias", sumar("victorias", victoria ? 1 : 0))
                        .append("estadisticas.derrotas", sumar("derrotas", derrota ? 1 : 0))
                        .append("estadisticas.horas_jugadas", sumar("horas_jugadas", horas))
                        .append("estadisticas.puntaje_habilidad", new Document("$max", List.of(
                                0, sumar("puntaje_habilidad", deltaPuntaje))))),
                new Document("$set", new Document("estadisticas.nivel",
                        new Document("$add", List.of(1, new Document("$toInt",
                                new Document("$floor", new Document("$divide", List.of(
                                        "$estadisticas.puntaje_habilidad", 100))))))))
        );

        if (mongoTemplate.getCollection("jugadores").updateOne(
                new Document("_id", new ObjectId(jugadorId)), pipeline
        ).getMatchedCount() == 0) {
            throw new ResponseStatusException(NOT_FOUND, "Jugador no encontrado");
        }

        // updateOne no emite eventos de guardado: se invalidan a mano los
        // reportes que leen jugadores (clasificador, RF-49)
        reporteCache.invalidar("jugadores");
        logroService.evaluarLogros(jugadorId);
    }

    private Document sumar(String campo, Number incremento) {
        return new Document("$add", List.of(
                new Document("$ifNull", List.of("$estadisticas." + campo, 0)),
                incremento));
    }

}
