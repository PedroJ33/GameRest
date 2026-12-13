package com.example.gamerest.service;

import com.example.gamerest.dto.ColaRequest;
import com.example.gamerest.dto.EmparejamientoResponse;
import com.example.gamerest.dto.PartidaEnCursoRequest;
import com.example.gamerest.dto.PartidaEnCursoResponse;
import com.example.gamerest.entity.Jugador;
import com.example.gamerest.entity.Videojuego;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.repository.VideojuegoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// J-05 / RF-39: cola de emparejamiento por videojuego y modo.
//   cola:{videojuegoId}:{modo}  -> conjunto ordenado, puntaje = puntaje de habilidad
//   cola:jugador:{jugadorId}    -> "videojuegoId|modo|ingresoEpochMs", con TTL
// Un jugador solo puede estar en una cola. Al entrar se busca el grupo de
// N jugadores más parejo que lo incluya (diferencia de puntaje <= rango);
// si existe, sale de la cola y se crea la partida en curso (J-03).
// Si el TTL de un jugador vence, se le saca de la cola en la siguiente lectura.
@Service
public class EmparejamientoService {

    private final StringRedisTemplate redis;
    private final JugadorRepository jugadorRepository;
    private final VideojuegoRepository videojuegoRepository;
    private final PartidaEnCursoService partidaEnCursoService;
    private final int jugadoresPorPartida;
    private final double rango;
    private final Duration espera;
    private final Clock reloj;

    public EmparejamientoService(
            StringRedisTemplate redis,
            JugadorRepository jugadorRepository,
            VideojuegoRepository videojuegoRepository,
            PartidaEnCursoService partidaEnCursoService,
            @Value("${gamerest.emparejamiento.jugadores-por-partida:2}") int jugadoresPorPartida,
            @Value("${gamerest.emparejamiento.rango:100}") double rango,
            @Value("${gamerest.emparejamiento.espera-maxima:PT30M}") Duration espera,
            Clock reloj
    ) {
        this.redis = redis;
        this.jugadorRepository = jugadorRepository;
        this.videojuegoRepository = videojuegoRepository;
        this.partidaEnCursoService = partidaEnCursoService;
        this.jugadoresPorPartida = jugadoresPorPartida;
        this.rango = rango;
        this.espera = espera;
        this.reloj = reloj;
    }

    // Jugador en espera, ordenable por puntaje
    record Candidato(String jugadorId, double puntaje) {
    }

    static String claveCola(String videojuegoId, String modo) {
        return "cola:" + videojuegoId + ":" + modo.toLowerCase();
    }

    static String claveJugador(String jugadorId) {
        return "cola:jugador:" + jugadorId;
    }

    // Entrar a la cola
    public EmparejamientoResponse entrar(String jugadorId, ColaRequest request) {
        validarColaExiste(request);
        Jugador jugador = jugadorRepository.findById(jugadorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El jugador no existe"));
        double puntaje = jugador.getEstadisticas() == null || jugador.getEstadisticas().getPuntajeHabilidad() == null
                ? 0 : jugador.getEstadisticas().getPuntajeHabilidad();
        String cola = claveCola(request.videojuegoId(), request.modo());

        try {
            if (Boolean.TRUE.equals(redis.hasKey(PartidaEnCursoService.claveJugador(jugadorId)))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya estás jugando una partida en curso");
            }
            String valor = request.videojuegoId() + "|" + request.modo() + "|" + reloj.millis();
            if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(claveJugador(jugadorId), valor, espera))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya estás en una cola de emparejamiento");
            }
            redis.opsForZSet().add(cola, jugadorId, puntaje);

            Optional<List<Candidato>> grupo = mejorGrupoCon(candidatos(cola), jugadorId, jugadoresPorPartida, rango);
            if (grupo.isPresent()) {
                Optional<PartidaEnCursoResponse> partida = crearPartida(cola, request, grupo.get());
                if (partida.isPresent()) {
                    return new EmparejamientoResponse("EMPAREJADO", request.videojuegoId(), request.modo(),
                            null, null, tamano(cola), partida.get());
                }
            }
            return estado(jugadorId);
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    // Salir de la cola
    public void salir(String jugadorId) {
        try {
            String valor = redis.opsForValue().get(claveJugador(jugadorId));
            if (valor == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No estás en ninguna cola");
            }
            String[] partes = valor.split("\\|");
            redis.opsForZSet().remove(claveCola(partes[0], partes[1]), jugadorId);
            redis.delete(claveJugador(jugadorId));
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    // Estado del jugador: en cola, emparejado o libre
    public EmparejamientoResponse estado(String jugadorId) {
        try {
            String partidaId = redis.opsForValue().get(PartidaEnCursoService.claveJugador(jugadorId));
            if (partidaId != null) {
                return new EmparejamientoResponse("EMPAREJADO", null, null, null, null, null,
                        partidaEnCursoService.consultar(partidaId));
            }
            String valor = redis.opsForValue().get(claveJugador(jugadorId));
            if (valor == null) {
                return new EmparejamientoResponse("LIBRE", null, null, null, null, null, null);
            }
            String[] partes = valor.split("\\|");
            String cola = claveCola(partes[0], partes[1]);
            Long rangoEnCola = redis.opsForZSet().rank(cola, jugadorId);
            long esperaSegundos = (reloj.millis() - Long.parseLong(partes[2])) / 1000;
            return new EmparejamientoResponse("EN_COLA", partes[0], partes[1],
                    rangoEnCola == null ? null : rangoEnCola + 1, esperaSegundos, tamano(cola), null);
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    // Jugadores en espera de una cola, de menor a mayor puntaje
    public List<EmparejamientoResponse.EnEspera> listar(String videojuegoId, String modo) {
        try {
            List<Candidato> candidatos = candidatos(claveCola(videojuegoId, modo));
            Map<String, String> alias = jugadorRepository.findAllById(
                            candidatos.stream().map(Candidato::jugadorId).toList()).stream()
                    .collect(Collectors.toMap(Jugador::getId, Jugador::getAlias, (a, b) -> a));
            List<EmparejamientoResponse.EnEspera> respuesta = new ArrayList<>();
            for (Candidato c : candidatos) {
                String valor = redis.opsForValue().get(claveJugador(c.jugadorId()));
                long esperaSegundos = valor == null ? 0
                        : (reloj.millis() - Long.parseLong(valor.split("\\|")[2])) / 1000;
                respuesta.add(new EmparejamientoResponse.EnEspera(
                        c.jugadorId(), alias.get(c.jugadorId()), c.puntaje(), esperaSegundos));
            }
            return respuesta;
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    // Emparejar toda la cola: forma todas las partidas posibles
    public EmparejamientoResponse.Ronda emparejar(ColaRequest request) {
        validarColaExiste(request);
        String cola = claveCola(request.videojuegoId(), request.modo());
        try {
            List<PartidaEnCursoResponse> partidas = new ArrayList<>();
            for (List<Candidato> grupo : formarGrupos(candidatos(cola), jugadoresPorPartida, rango)) {
                crearPartida(cola, request, grupo).ifPresent(partidas::add);
            }
            return new EmparejamientoResponse.Ronda(partidas.size(), partidas, tamano(cola));
        } catch (DataAccessException e) {
            throw noDisponible();
        }
    }

    // Sacar al grupo de la cola y crear su partida en curso.
    // Si otro proceso ya se llevó a alguno, o la partida no se puede crear,
    // se devuelve a la cola a quienes se sacó.
    private Optional<PartidaEnCursoResponse> crearPartida(String cola, ColaRequest request, List<Candidato> grupo) {
        List<Candidato> sacados = new ArrayList<>();
        for (Candidato c : grupo) {
            Long quitado = redis.opsForZSet().remove(cola, c.jugadorId());
            if (quitado != null && quitado > 0) {
                sacados.add(c);
            }
        }
        if (sacados.size() == grupo.size()) {
            try {
                PartidaEnCursoResponse partida = partidaEnCursoService.iniciar(new PartidaEnCursoRequest(
                        request.videojuegoId(), null, null, request.modo(), null,
                        grupo.stream().map(c -> new PartidaEnCursoRequest.Participante(c.jugadorId(), null, null))
                                .toList()));
                grupo.forEach(c -> redis.delete(claveJugador(c.jugadorId())));
                return Optional.of(partida);
            } catch (ResponseStatusException | IllegalArgumentException e) {
                // por ejemplo, alguien entró a otra partida mientras esperaba
            }
        }
        sacados.forEach(c -> redis.opsForZSet().add(cola, c.jugadorId(), c.puntaje()));
        return Optional.empty();
    }

    // Candidatos vigentes de la cola; quien ya no tiene su clave (TTL vencido) sale
    private List<Candidato> candidatos(String cola) {
        Set<ZSetOperations.TypedTuple<String>> filas = redis.opsForZSet().rangeWithScores(cola, 0, -1);
        List<Candidato> candidatos = new ArrayList<>();
        if (filas == null) {
            return candidatos;
        }
        for (ZSetOperations.TypedTuple<String> fila : filas) {
            if (Boolean.TRUE.equals(redis.hasKey(claveJugador(fila.getValue())))) {
                candidatos.add(new Candidato(fila.getValue(), fila.getScore() == null ? 0 : fila.getScore()));
            } else {
                redis.opsForZSet().remove(cola, fila.getValue());
            }
        }
        return candidatos;
    }

    private int tamano(String cola) {
        Long n = redis.opsForZSet().zCard(cola);
        return n == null ? 0 : n.intValue();
    }

    private void validarColaExiste(ColaRequest request) {
        Videojuego videojuego = videojuegoRepository.findById(request.videojuegoId())
                .orElseThrow(() -> new IllegalArgumentException("El videojuego no existe"));
        if (videojuego.getModos() != null && !videojuego.getModos().isEmpty()
                && videojuego.getModos().stream().noneMatch(m -> m.equalsIgnoreCase(request.modo()))) {
            throw new IllegalArgumentException("El modo no está permitido para este videojuego");
        }
    }

    // El grupo de n jugadores consecutivos (por puntaje) más parejo que incluye
    // al jugador, siempre que su diferencia de puntaje no supere el rango.
    static Optional<List<Candidato>> mejorGrupoCon(
            List<Candidato> ordenados, String jugadorId, int n, double rango) {
        int indice = -1;
        for (int i = 0; i < ordenados.size(); i++) {
            if (ordenados.get(i).jugadorId().equals(jugadorId)) {
                indice = i;
            }
        }
        if (indice < 0 || ordenados.size() < n) {
            return Optional.empty();
        }
        List<Candidato> mejor = null;
        double menorDiferencia = Double.MAX_VALUE;
        for (int inicio = Math.max(0, indice - n + 1); inicio <= indice && inicio + n <= ordenados.size(); inicio++) {
            List<Candidato> ventana = ordenados.subList(inicio, inicio + n);
            double diferencia = ventana.get(n - 1).puntaje() - ventana.get(0).puntaje();
            if (diferencia <= rango && diferencia < menorDiferencia) {
                menorDiferencia = diferencia;
                mejor = List.copyOf(ventana);
            }
        }
        return Optional.ofNullable(mejor);
    }

    // Todos los grupos de n que se pueden formar, de menor a mayor puntaje,
    // sin repetir jugadores. Quien no encaja en ningún grupo sigue esperando.
    static List<List<Candidato>> formarGrupos(List<Candidato> candidatos, int n, double rango) {
        List<Candidato> ordenados = new ArrayList<>(candidatos);
        ordenados.sort(Comparator.comparingDouble(Candidato::puntaje));
        List<List<Candidato>> grupos = new ArrayList<>();
        int i = 0;
        while (i + n <= ordenados.size()) {
            List<Candidato> ventana = ordenados.subList(i, i + n);
            if (ventana.get(n - 1).puntaje() - ventana.get(0).puntaje() <= rango) {
                grupos.add(List.copyOf(ventana));
                i += n;
            } else {
                i++;
            }
        }
        return grupos;
    }

    private ResponseStatusException noDisponible() {
        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "El servicio de emparejamiento no está disponible");
    }
}
