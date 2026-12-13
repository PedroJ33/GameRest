
package com.example.gamerest.controller;

import com.example.gamerest.config.JwtAuthenticationFilter;
import com.example.gamerest.dto.EquipoRequest;
import com.example.gamerest.dto.EquipoResponse;
import com.example.gamerest.service.EquipoService;
import java.util.List;
import com.example.gamerest.dto.EquipoResponse;
import com.example.gamerest.dto.MiembroEquipoRequest;
import jakarta.validation.Valid;
import com.example.gamerest.dto.CambiarCapitanRequest;
import com.example.gamerest.dto.EquipoResponse;
import jakarta.validation.Valid;
import com.example.gamerest.entity.Equipo;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/equipos")
public class EquipoController {

    private final EquipoService equipoService;

    public EquipoController(EquipoService equipoService) {
        this.equipoService = equipoService;
    }
    // Consultar estadísticas del equipo
    @GetMapping("/{equipoId}/estadisticas")
    public Equipo.Estadisticas consultarEstadisticas(
            @PathVariable String equipoId
    ) {
        return equipoService.consultarEstadisticas(equipoId);
    }
    // Consultar miembros activos
    @GetMapping("/{equipoId}/miembros")
    public List<Equipo.Miembro> listarMiembrosActivos(
            @PathVariable String equipoId
    ) {
        return equipoService.listarMiembrosActivos(equipoId);
    }

    // Consultar historial de miembros
    @GetMapping("/{equipoId}/miembros/historial")
    public List<Equipo.Miembro> listarHistorialMiembros(
            @PathVariable String equipoId
    ) {
        return equipoService.listarHistorialMiembros(equipoId);
    }


    // Listar todos los equipos
    @GetMapping
    public List<EquipoResponse> listarEquipos() {
        return equipoService.listarEquipos();
    }

    // Buscar equipo por ID
    @GetMapping("/{id}")
    public EquipoResponse buscarPorId(@PathVariable String id) {
        return equipoService.buscarPorId(id);
    }
    // Transferir capitanía
    @PutMapping("/{equipoId}/capitan")
    public EquipoResponse cambiarCapitan(
            @PathVariable String equipoId,
            @Valid @RequestBody CambiarCapitanRequest request,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        return equipoService.cambiarCapitan(equipoId, request, jugadorAutenticadoId);
    }

    // Retirar integrante de un equipo
    @DeleteMapping("/{equipoId}/miembros/{jugadorId}")
    public EquipoResponse retirarMiembro(
            @PathVariable String equipoId,
            @PathVariable String jugadorId,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        return equipoService.retirarMiembro(equipoId, jugadorId, jugadorAutenticadoId);
    }


    // Buscar equipos por país
    @GetMapping("/pais/{pais}")
    public List<EquipoResponse> listarPorPais(
            @PathVariable String pais
    ) {
        return equipoService.listarPorPais(pais);
    }

    // Agregar integrante a un equipo
    @PostMapping("/{equipoId}/miembros")
    public EquipoResponse agregarMiembro(
            @PathVariable String equipoId,
            @Valid @RequestBody MiembroEquipoRequest request,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        return equipoService.agregarMiembro(equipoId, request, jugadorAutenticadoId);
    }



    // Crear equipo
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EquipoResponse crearEquipo(
            @Valid @RequestBody EquipoRequest request,
            @RequestAttribute(JwtAuthenticationFilter.ATRIBUTO_JUGADOR) String jugadorAutenticadoId
    ) {
        return equipoService.crearEquipo(request, jugadorAutenticadoId);
    }
}
