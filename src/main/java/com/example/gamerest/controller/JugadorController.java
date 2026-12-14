package com.example.gamerest.controller;

import com.example.gamerest.config.JwtAuthenticationFilter;
import org.springframework.web.server.ResponseStatusException;

import com.example.gamerest.dto.JugadorRequest;
import com.example.gamerest.dto.JugadorResponse;
import com.example.gamerest.service.JugadorService;
import com.example.gamerest.service.SesionService;
import com.example.gamerest.dto.JugadorUpdateRequest;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import com.example.gamerest.dto.LoginRequest;
import com.example.gamerest.dto.LoginResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/jugadores")
public class JugadorController {

    private final JugadorService jugadorService;
    private final SesionService sesionService;

    public JugadorController(JugadorService jugadorService, SesionService sesionService) {
        this.jugadorService = jugadorService;
        this.sesionService = sesionService;
    }

    // Registrar jugador
    @PostMapping("/registro")
    public ResponseEntity<JugadorResponse> registrarJugador(
            @Valid @RequestBody JugadorRequest request) {

        JugadorResponse respuesta =
                jugadorService.registrarJugador(request);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(respuesta);
    }

    // Listar todos los jugadores
    @GetMapping
    public ResponseEntity<List<JugadorResponse>> listarJugadores() {
        return ResponseEntity.ok(
                jugadorService.listarJugadores()
        );
    }

    // Consultar jugador por ID
    @GetMapping("/{id}")
    public ResponseEntity<JugadorResponse> buscarPorId(
            @PathVariable String id) {

        return ResponseEntity.ok(
                jugadorService.buscarPorId(id)
        );
    }

    // Buscar por alias
    @GetMapping("/buscar")
    public ResponseEntity<List<JugadorResponse>> buscarPorAlias(
            @RequestParam String alias) {

        return ResponseEntity.ok(
                jugadorService.buscarPorAlias(alias)
        );
    }

    // Filtrar por país
    @GetMapping("/pais/{pais}")
    public ResponseEntity<List<JugadorResponse>> buscarPorPais(
            @PathVariable String pais) {

        return ResponseEntity.ok(
                jugadorService.buscarPorPais(pais)
        );
    }

    // Filtrar por plataforma
    @GetMapping("/plataforma/{plataforma}")
    public ResponseEntity<List<JugadorResponse>> buscarPorPlataforma(
            @PathVariable String plataforma) {

        return ResponseEntity.ok(
                jugadorService.buscarPorPlataforma(plataforma)
        );
    }

    // Filtrar por género favorito
    @GetMapping("/genero/{genero}")
    public ResponseEntity<List<JugadorResponse>> buscarPorGenero(
            @PathVariable String genero) {

        return ResponseEntity.ok(
                jugadorService.buscarPorGenero(genero)
        );
    }

    // Filtrar por nivel
    @GetMapping("/nivel/{nivel}")
    public ResponseEntity<List<JugadorResponse>> buscarPorNivel(
            @PathVariable Integer nivel) {

        return ResponseEntity.ok(
                jugadorService.buscarPorNivel(nivel)
        );
    }


    // Actualizar perfil del jugador autenticado
    @PutMapping("/{id}")
    public ResponseEntity<?> actualizarPerfil(
            @PathVariable String id,
            @Valid @RequestBody JugadorUpdateRequest request,
            HttpServletRequest httpRequest) {

        String jugadorAutenticadoId = (String) httpRequest.getAttribute(
                JwtAuthenticationFilter.ATRIBUTO_JUGADOR);

        // Comprobar que el jugador modifica su propio perfil (RF-08)
        if (!id.equals(jugadorAutenticadoId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No puedes modificar el perfil de otro jugador");
        }

        return ResponseEntity.ok(
                jugadorService.actualizarPerfil(id, request)
        );
    }


    // Iniciar sesión
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> iniciarSesion(
            @Valid @RequestBody LoginRequest request) {

        LoginResponse respuesta = jugadorService.iniciarSesion(request);

        // J-04: la sesión queda activa en Redis con expiración
        sesionService.abrir(respuesta.getToken());

        return ResponseEntity.ok(respuesta);
    }



}
