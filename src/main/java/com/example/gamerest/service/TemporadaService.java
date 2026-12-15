
package com.example.gamerest.service;

import com.example.gamerest.dto.TemporadaRequest;
import com.example.gamerest.dto.TemporadaResponse;
import com.example.gamerest.entity.Temporada;
import com.example.gamerest.repository.TemporadaRepository;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class TemporadaService {

    private static final Logger log = LoggerFactory.getLogger(TemporadaService.class);

    private final TemporadaRepository temporadaRepository;
    private final MongoTemplate mongoTemplate;

    public TemporadaService(
            TemporadaRepository temporadaRepository,
            MongoTemplate mongoTemplate
    ) {
        this.temporadaRepository = temporadaRepository;
        this.mongoTemplate = mongoTemplate;
    }

    // RF-25: una sola temporada ACTIVA a la vez. La comprobación de
    // crearTemporada no resiste dos altas simultáneas; este índice único
    // parcial sí (la segunda falla con DuplicateKeyException, 409). La
    // creación automática de índices del proyecto está apagada. Si Atlas ya
    // tiene dos activas el índice no se puede crear: se registra y hay que
    // cerrar una a mano.
    @PostConstruct
    void crearIndiceUnicaActiva() {
        try {
            mongoTemplate.indexOps(Temporada.class).createIndex(
                    new Index().on("estado", Sort.Direction.ASC)
                            .named("una_temporada_activa")
                            .unique()
                            .partial(PartialIndexFilter.of(
                                    Criteria.where("estado")
                                            .is(Temporada.EstadoTemporada.ACTIVA.name()))));
        } catch (DataAccessException e) {
            log.error("No se pudo crear el índice de temporada activa única: {}", e.toString());
        }
    }

    // Registrar una temporada
    public TemporadaResponse crearTemporada(TemporadaRequest request) {

        if (!request.fechaInicio().isBefore(request.fechaFin())) {
            throw new IllegalArgumentException(
                    "La fecha de inicio debe ser anterior a la fecha de finalización"
            );
        }

        // Verificar que no existan temporadas con fechas superpuestas
        List<Temporada> temporadasSuperpuestas =
                temporadaRepository
                        .findByFechaInicioLessThanEqualAndFechaFinGreaterThanEqual(
                                request.fechaFin(),
                                request.fechaInicio()
                        );

        if (!temporadasSuperpuestas.isEmpty()) {
            throw new IllegalArgumentException(
                    "Las fechas se superponen con otra temporada registrada"
            );
        }

        // Verificar que no exista otra temporada activa
        boolean existeTemporadaActiva =
                !temporadaRepository
                        .findByEstado(Temporada.EstadoTemporada.ACTIVA)
                        .isEmpty();

        if (existeTemporadaActiva) {
            throw new ResponseStatusException(CONFLICT,
                    "Ya existe una temporada activa"
            );
        }

        Temporada temporada = new Temporada();

        temporada.setNombre(request.nombre());
        temporada.setFechaInicio(request.fechaInicio());
        temporada.setFechaFin(request.fechaFin());
        temporada.setEstado(Temporada.EstadoTemporada.ACTIVA);

        Temporada guardada = temporadaRepository.save(temporada);

        return convertirResponse(guardada);
    }

    // Consultar todas las temporadas
    public List<TemporadaResponse> listarTemporadas() {
        return temporadaRepository.findAll()
                .stream()
                .map(this::convertirResponse)
                .toList();
    }

    // Consultar una temporada por ID
    public TemporadaResponse buscarPorId(String id) {

        Temporada temporada = temporadaRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No se encontró la temporada con ID: " + id
                ));

        return convertirResponse(temporada);
    }

    // Consultar temporadas por estado
    public List<TemporadaResponse> listarPorEstado(
            Temporada.EstadoTemporada estado
    ) {
        return temporadaRepository.findByEstado(estado)
                .stream()
                .map(this::convertirResponse)
                .toList();
    }

    // Cerrar una temporada
    public TemporadaResponse cerrarTemporada(String id) {

        Temporada temporada = temporadaRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "No se encontró la temporada con ID: " + id
                ));

        if (temporada.getEstado() != Temporada.EstadoTemporada.ACTIVA) {
            throw new IllegalArgumentException(
                    "La temporada no se encuentra activa"
            );
        }

        temporada.setEstado(Temporada.EstadoTemporada.FINALIZADA);

        Temporada temporadaActualizada =
                temporadaRepository.save(temporada);

        return convertirResponse(temporadaActualizada);
    }




    // Convertir entidad a respuesta
    private TemporadaResponse convertirResponse(Temporada temporada) {

        return new TemporadaResponse(
                temporada.getId(),
                temporada.getNombre(),
                temporada.getFechaInicio(),
                temporada.getFechaFin(),
                temporada.getEstado()
        );
    }
}

