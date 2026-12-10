
package com.example.gamerest.dto;

import com.example.gamerest.entity.Equipo;

import java.time.LocalDateTime;
import java.util.List;

public record EquipoResponse(

        String id,
        String nombre,
        String tag,
        String pais,
        String capitanId,
        LocalDateTime fechaCreacion,
        List<Equipo.Miembro> miembros,
        Equipo.Estadisticas estadisticas

) {
}
