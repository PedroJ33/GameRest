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

@Service
public class JugadorService {

    private final JugadorRepository jugadorRepository;
    private final JwtService jwtService;
    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    public JugadorService(
            JugadorRepository jugadorRepository,
            JwtService jwtService) {

        this.jugadorRepository = jugadorRepository;
        this.jwtService = jwtService;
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
    private JugadorResponse convertirAResponse(Jugador jugador) {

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




    // Actualizar estadísticas después de finalizar una partida
    public void actualizarEstadisticasPartida(
            String jugadorId,
            boolean victoria,
            Double horasJugadas) {

        Jugador jugador = jugadorRepository.findById(jugadorId)
                .orElseThrow(() ->
                        new ResponseStatusException(NOT_FOUND, "Jugador no encontrado"));

        Jugador.Estadisticas estadisticas =
                jugador.getEstadisticas();

        if (estadisticas == null) {
            estadisticas = new Jugador.Estadisticas();
        }

        // Incrementar partidas jugadas
        int partidas = estadisticas.getPartidasJugadas() != null
                ? estadisticas.getPartidasJugadas() : 0;

        estadisticas.setPartidasJugadas(partidas + 1);

        // Actualizar victorias, derrotas y puntaje
        double puntaje = estadisticas.getPuntajeHabilidad() != null
                ? estadisticas.getPuntajeHabilidad() : 0.0;

        if (victoria) {

            int victorias = estadisticas.getVictorias() != null
                    ? estadisticas.getVictorias() : 0;

            estadisticas.setVictorias(victorias + 1);
            puntaje += 10;

        } else {

            int derrotas = estadisticas.getDerrotas() != null
                    ? estadisticas.getDerrotas() : 0;

            estadisticas.setDerrotas(derrotas + 1);
            puntaje = Math.max(0, puntaje - 10);
        }

        estadisticas.setPuntajeHabilidad(puntaje);

        // Calcular nivel: 1 nivel por cada 100 puntos
        estadisticas.setNivel(
                1 + (int) (puntaje / 100)
        );

        // Acumular horas jugadas
        double horasActuales = estadisticas.getHorasJugadas() != null
                ? estadisticas.getHorasJugadas() : 0.0;

        if (horasJugadas != null && horasJugadas > 0) {
            estadisticas.setHorasJugadas(
                    horasActuales + horasJugadas
            );
        }

        jugador.setEstadisticas(estadisticas);

        jugadorRepository.save(jugador);
    }




}
