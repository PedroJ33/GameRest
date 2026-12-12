package com.example.gamerest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.ConversionFailedException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Map;

// Respuesta de error única para toda la API (RFC 9457, ProblemDetail):
// {status, title, detail, instance}. La clase base ya traduce los errores
// de Spring MVC y los ResponseStatusException (404, 409, 401...) que lanzan
// los servicios; aquí se agregan los casos propios del proyecto.
@RestControllerAdvice
public class ManejadorErrores extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    // Reglas de negocio y datos inválidos que validan los servicios
    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail argumentoInvalido(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    // Un id de referencia que no tiene formato de ObjectId
    @ExceptionHandler(ConversionFailedException.class)
    ProblemDetail conversionFallida(ConversionFailedException e) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Valor con formato inválido: " + e.getValue()
        );
    }

    // Choque con un índice único (por ejemplo, dos altas simultáneas)
    @ExceptionHandler(DuplicateKeyException.class)
    ProblemDetail duplicado(DuplicateKeyException e) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                "Ya existe un registro con esos datos"
        );
    }

    // Cualquier otro error: se registra y no se exponen detalles internos
    @ExceptionHandler(Exception.class)
    ProblemDetail inesperado(Exception e) {
        log.error("Error no controlado", e);
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Error interno del servidor"
        );
    }

    // Validaciones de @Valid: se indica qué campo falló y por qué
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        Map<String, String> errores = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(error ->
                errores.putIfAbsent(error.getField(), error.getDefaultMessage()));

        ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Hay campos inválidos"
        );
        problema.setProperty("errores", errores);

        return ResponseEntity.badRequest().body(problema);
    }
}
