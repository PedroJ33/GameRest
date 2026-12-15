
package com.example.gamerest.service;

import com.example.gamerest.dto.EquipoRequest;
import com.example.gamerest.dto.EquipoResponse;
import com.example.gamerest.entity.Equipo;
import com.example.gamerest.repository.EquipoRepository;
import com.example.gamerest.repository.JugadorRepository;
import com.example.gamerest.dto.MiembroEquipoRequest;
import com.example.gamerest.dto.CambiarCapitanRequest;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class EquipoService {

    private final EquipoRepository equipoRepository;
    private final JugadorRepository jugadorRepository;
    private final MongoTemplate mongoTemplate;

    public EquipoService(
            EquipoRepository equipoRepository,
            JugadorRepository jugadorRepository,
            MongoTemplate mongoTemplate
    ) {
        this.equipoRepository = equipoRepository;
        this.jugadorRepository = jugadorRepository;
        this.mongoTemplate = mongoTemplate;
    }

    // RF-15 / RF-19: suma una partida finalizada a las estadísticas del
    // equipo, con $inc atómico. Mismo criterio que el reporte de mejores
    // equipos: gana si un miembro gana, pierde si un miembro pierde y nadie
    // gana; si no, solo cuenta como jugada.
    public void registrarPartida(String equipoId, boolean victoria, boolean derrota) {
        Update inc = new Update().inc("estadisticas.partidasJugadas", 1);
        if (victoria) {
            inc.inc("estadisticas.victorias", 1);
        } else if (derrota) {
            inc.inc("estadisticas.derrotas", 1);
        }
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(equipoId)), inc, Equipo.class);
    }

    // Crear equipo
    public EquipoResponse crearEquipo(
            EquipoRequest request,
            String jugadorAutenticadoId
    ) {

        // El creador queda como capitán (RF-16): debe ser quien inició sesión
        if (!request.capitanId().equals(jugadorAutenticadoId)) {
            throw new ResponseStatusException(FORBIDDEN,
                    "El capitán del equipo debe ser el jugador autenticado"
            );
        }

        // Validar nombre único
        if (equipoRepository.existsByNombreIgnoreCase(request.nombre())) {
            throw new ResponseStatusException(CONFLICT,
                    "Ya existe un equipo con ese nombre"
            );
        }

        // Validar tag único
        if (equipoRepository.existsByTagIgnoreCase(request.tag())) {
            throw new ResponseStatusException(CONFLICT,
                    "Ya existe un equipo con ese tag"
            );
        }

        // Verificar que el jugador exista
        if (!jugadorRepository.existsById(request.capitanId())) {
            throw new IllegalArgumentException(
                    "No existe el jugador que desea crear el equipo"
            );
        }

        // Verificar que no pertenezca a otro equipo activo
        List<Equipo> equiposJugador =
                equipoRepository.findByMiembrosJugadorId(request.capitanId());

        for (Equipo equipoExistente : equiposJugador) {

            boolean esMiembroActivo = equipoExistente.getMiembros()
                    .stream()
                    .anyMatch(miembro ->
                            miembro.getJugadorId().equals(request.capitanId())
                                    && miembro.getFechaSalida() == null
                    );

            if (esMiembroActivo) {
                throw new IllegalArgumentException(
                        "El jugador ya pertenece a otro equipo"
                );
            }
        }

        // Crear equipo
        LocalDateTime ahora = LocalDateTime.now();

        Equipo equipo = new Equipo();

        equipo.setNombre(request.nombre());
        equipo.setTag(request.tag());
        equipo.setPais(request.pais());
        equipo.setCapitanId(request.capitanId());
        equipo.setFechaCreacion(ahora);

        // Registrar al creador como primer miembro y capitán
        Equipo.Miembro capitan = new Equipo.Miembro(
                request.capitanId(),
                "CAPITAN",
                ahora,
                null
        );

        equipo.setMiembros(new ArrayList<>(List.of(capitan)));

        // Inicializar estadísticas
        equipo.setEstadisticas(new Equipo.Estadisticas(
                0, 0, 0, 0
        ));

        Equipo guardado = equipoRepository.save(equipo);

        return convertirResponse(guardado);
    }

    // Consultar todos los equipos
    public List<EquipoResponse> listarEquipos() {
        return equipoRepository.findAll()
                .stream()
                .map(this::convertirResponse)
                .toList();
    }

    // Buscar equipo por ID
    public EquipoResponse buscarPorId(String id) {

        Equipo equipo = equipoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No se encontró el equipo con ID: " + id
                ));

        return convertirResponse(equipo);
    }

    // Buscar equipos por país
    public List<EquipoResponse> listarPorPais(String pais) {
        return equipoRepository.findByPaisIgnoreCase(pais)
                .stream()
                .map(this::convertirResponse)
                .toList();
    }

    // Agregar integrante a un equipo
    public EquipoResponse agregarMiembro(
            String equipoId,
            MiembroEquipoRequest request,
            String jugadorAutenticadoId
    ) {

        // Verificar que el equipo exista
        Equipo equipo = equipoRepository.findById(equipoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No se encontró el equipo"
                ));

        validarCapitan(equipo, jugadorAutenticadoId);

        // Verificar que el jugador exista
        if (!jugadorRepository.existsById(request.jugadorId())) {
            throw new IllegalArgumentException(
                    "No existe el jugador que desea agregar"
            );
        }

        // Verificar que no esté ya en este equipo
        boolean yaEsMiembro = equipo.getMiembros().stream()
                .anyMatch(miembro ->
                        miembro.getJugadorId().equals(request.jugadorId())
                                && miembro.getFechaSalida() == null
                );

        if (yaEsMiembro) {
            throw new IllegalArgumentException(
                    "El jugador ya pertenece a este equipo"
            );
        }

        // Verificar que no pertenezca a otro equipo activo
        List<Equipo> equiposJugador =
                equipoRepository.findByMiembrosJugadorId(
                        request.jugadorId()
                );

        for (Equipo equipoExistente : equiposJugador) {

            if (equipoExistente.getId().equals(equipoId)) {
                continue;
            }

            boolean miembroActivo = equipoExistente.getMiembros()
                    .stream()
                    .anyMatch(miembro ->
                            miembro.getJugadorId().equals(request.jugadorId())
                                    && miembro.getFechaSalida() == null
                    );

            if (miembroActivo) {
                throw new IllegalArgumentException(
                        "El jugador ya pertenece a otro equipo"
                );
            }
        }

        // Registrar el nuevo integrante
        Equipo.Miembro nuevoMiembro = new Equipo.Miembro(
                request.jugadorId(),
                request.rol(),
                java.time.LocalDateTime.now(),
                null
        );

        // $push con el filtro dentro de la escritura: no reescribe el
        // documento (no pisa cambios simultáneos) y dos altas del mismo
        // jugador no pasan las dos.
        if (mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(equipoId)
                        .and("miembros").not().elemMatch(
                                Criteria.where("jugadorId").is(request.jugadorId())
                                        .and("fechaSalida").is(null))),
                new Update().push("miembros", nuevoMiembro),
                Equipo.class
        ).getMatchedCount() == 0) {
            throw new IllegalArgumentException(
                    "El jugador ya pertenece a este equipo"
            );
        }

        return convertirResponse(equipoRepository.findById(equipoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No se encontró el equipo"
                )));
    }

    // Retirar integrante de un equipo
    public EquipoResponse retirarMiembro(
            String equipoId,
            String jugadorId,
            String jugadorAutenticadoId
    ) {

        Equipo equipo = equipoRepository.findById(equipoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No se encontró el equipo"
                ));

        validarCapitan(equipo, jugadorAutenticadoId);

        Equipo.Miembro miembro = equipo.getMiembros().stream()
                .filter(m ->
                        m.getJugadorId().equals(jugadorId)
                                && m.getFechaSalida() == null
                )
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "El jugador no es un integrante activo del equipo"
                ));

        // No permitir retirar al capitán actual
        if (jugadorId.equals(equipo.getCapitanId())) {
            throw new IllegalArgumentException(
                    "No se puede retirar al capitán sin transferir primero la capitanía"
            );
        }




        // Registrar fecha de salida sin eliminar el historial
        miembro.setFechaSalida(java.time.LocalDateTime.now());

        Equipo actualizado = equipoRepository.save(equipo);

        return convertirResponse(actualizado);
    }

    // Transferir la capitanía del equipo
    public EquipoResponse cambiarCapitan(
            String equipoId,
            CambiarCapitanRequest request,
            String jugadorAutenticadoId
    ) {

        Equipo equipo = equipoRepository.findById(equipoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No se encontró el equipo"
                ));

        validarCapitan(equipo, jugadorAutenticadoId);

        String nuevoCapitanId = request.nuevoCapitanId();

        // Verificar que el nuevo capitán sea diferente al actual
        if (nuevoCapitanId.equals(equipo.getCapitanId())) {
            throw new IllegalArgumentException(
                    "El jugador ya es el capitán del equipo"
            );
        }

        // Verificar que el nuevo capitán sea integrante activo
        Equipo.Miembro nuevoCapitan = equipo.getMiembros().stream()
                .filter(miembro ->
                        miembro.getJugadorId().equals(nuevoCapitanId)
                                && miembro.getFechaSalida() == null
                )
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "El nuevo capitán debe ser un integrante activo del equipo"
                ));

        // Cambiar el rol del capitán anterior
        equipo.getMiembros().stream()
                .filter(miembro ->
                        miembro.getJugadorId().equals(equipo.getCapitanId())
                                && miembro.getFechaSalida() == null
                )
                .findFirst()
                .ifPresent(miembro -> miembro.setRol("JUGADOR"));

        // Asignar el nuevo capitán
        nuevoCapitan.setRol("CAPITAN");
        equipo.setCapitanId(nuevoCapitanId);

        Equipo actualizado = equipoRepository.save(equipo);

        return convertirResponse(actualizado);
    }
    // Consultar miembros activos del equipo
    public List<Equipo.Miembro> listarMiembrosActivos(String equipoId) {
        Equipo equipo = equipoRepository.findById(equipoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Equipo no encontrado"));

        if (equipo.getMiembros() == null) {
            return List.of();
        }

        return equipo.getMiembros().stream()
                .filter(miembro -> miembro.getFechaSalida() == null)
                .toList();
    }

    // Consultar historial de miembros del equipo
    public List<Equipo.Miembro> listarHistorialMiembros(String equipoId) {
        Equipo equipo = equipoRepository.findById(equipoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Equipo no encontrado"));

        if (equipo.getMiembros() == null) {
            return List.of();
        }

        return equipo.getMiembros();
    }
    // Consultar estadísticas del equipo
    public Equipo.Estadisticas consultarEstadisticas(String equipoId) {
        Equipo equipo = equipoRepository.findById(equipoId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Equipo no encontrado"));

        if (equipo.getEstadisticas() == null) {
            return new Equipo.Estadisticas();
        }

        return equipo.getEstadisticas();
    }





    // Convertir entidad a DTO
    // RF-17 y RF-18: solo el capitán administra los miembros y la capitanía
    private void validarCapitan(Equipo equipo, String jugadorAutenticadoId) {
        if (!equipo.getCapitanId().equals(jugadorAutenticadoId)) {
            throw new ResponseStatusException(FORBIDDEN,
                    "Solo el capitán puede administrar el equipo"
            );
        }
    }

    private EquipoResponse convertirResponse(Equipo equipo) {

        return new EquipoResponse(
                equipo.getId(),
                equipo.getNombre(),
                equipo.getTag(),
                equipo.getPais(),
                equipo.getCapitanId(),
                equipo.getFechaCreacion(),
                equipo.getMiembros(),
                equipo.getEstadisticas()
        );
    }
}
