package com.localagent.common.controller;

import com.localagent.common.dto.ErrorCode;
import com.localagent.common.dto.ErrorResponse;
import com.localagent.agent.model.AgentExecutionException;
import com.localagent.common.model.ModelBusyException;
import com.localagent.common.model.ModelNotAllowedException;
import com.localagent.common.model.ModelUnavailableException;
import com.localagent.common.model.DomainException;
import com.localagent.arena.model.BattleNotFoundException;
import com.localagent.arena.model.EvaluationNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Traduce excepciones de dominio y aplicación a HTTP con un formato único {success, error, message}.
 * El dominio no sabe nada de códigos de estado.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BattleNotFoundException.class)
    ResponseEntity<ErrorResponse> notFound(BattleNotFoundException e) {
        return build(HttpStatus.NOT_FOUND, ErrorCode.BATTLE_NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(EvaluationNotFoundException.class)
    ResponseEntity<ErrorResponse> evaluationNotFound(EvaluationNotFoundException e) {
        return build(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, e.getMessage());
    }

    /**
     * Toda regla de negocio incumplida (cantidad inválida, stock, límites de la orden, objetivo ya alcanzado) es
     * un 422 con el mismo código: la petición está bien formada, pero el negocio no la acepta. Un 400 queda
     * reservado para la validación de entrada. Los mensajes de dominio son seguros para el cliente.
     */
    @ExceptionHandler(DomainException.class)
    ResponseEntity<ErrorResponse> businessRule(DomainException e) {
        return build(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.BUSINESS_RULE_VIOLATION, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> validation(MethodArgumentNotValidException e) {
        List<ErrorResponse.Detail> details = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new ErrorResponse.Detail(f.getField(), f.getDefaultMessage())).toList();
        return validationError(details);
    }

    /** Restricciones sobre parámetros de ruta o de consulta (por ejemplo @Positive en un {id}). */
    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ErrorResponse> parameterValidation(HandlerMethodValidationException e) {
        List<ErrorResponse.Detail> details = e.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream()
                        .map(err -> new ErrorResponse.Detail(r.getMethodParameter().getParameterName(), err.getDefaultMessage())))
                .toList();
        return validationError(details);
    }

    /** El texto de message resume los campos (compatibilidad y lectura humana); details los trae uno a uno. */
    private static ResponseEntity<ErrorResponse> validationError(List<ErrorResponse.Detail> details) {
        String summary = details.stream().map(d -> d.field() + ": " + d.message()).collect(Collectors.joining("; "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(ErrorCode.VALIDATION_ERROR, summary, details));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> unreadable(HttpMessageNotReadableException e) {
        return build(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST,
                "El cuerpo de la petición no es un JSON válido o tiene campos con un tipo incorrecto. "
                        + "Ejemplo: {\"message\": \"¿Qué productos tienen stock crítico?\"}");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ErrorResponse> unsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        return build(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                "El tipo de contenido no está soportado: envía el cuerpo como application/json");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ErrorResponse> missingParam(MissingServletRequestParameterException e) {
        String hint = "date".equals(e.getParameterName()) ? " (formato yyyy-MM-dd, por ejemplo 2026-09-29)" : "";
        return build(HttpStatus.BAD_REQUEST, ErrorCode.MISSING_PARAMETER,
                "Falta el parámetro obligatorio '" + e.getParameterName() + "'" + hint);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorResponse> typeMismatch(MethodArgumentTypeMismatchException e) {
        String expected = LocalDate.class.equals(e.getRequiredType()) ? "una fecha con formato yyyy-MM-dd"
                : e.getRequiredType() != null && Number.class.isAssignableFrom(
                org.springframework.util.ClassUtils.resolvePrimitiveIfNecessary(e.getRequiredType()))
                ? "un número" : "un valor válido";
        return build(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PARAMETER,
                "El parámetro '%s' debe ser %s, pero se recibió '%s'".formatted(e.getName(), expected, e.getValue()));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorResponse> noResource(NoResourceFoundException e) {
        return build(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "La ruta '/" + e.getResourcePath()
                + "' no existe. La documentación está en /swagger-ui/index.html");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErrorResponse> wrongMethod(HttpRequestMethodNotSupportedException e) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED,
                "El método " + e.getMethod() + " no está permitido en esta ruta");
    }

    /** El modelo local atiende una consulta cada vez: se rechaza en lugar de encolar sin límite. */
    @ExceptionHandler(ModelBusyException.class)
    ResponseEntity<ErrorResponse> modelBusy(ModelBusyException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "5")
                .body(ErrorResponse.of(ErrorCode.MODEL_BUSY, e.getMessage()));
    }

    @ExceptionHandler(ModelNotAllowedException.class)
    ResponseEntity<ErrorResponse> modelNotAllowed(ModelNotAllowedException e) {
        return build(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.MODEL_NOT_ALLOWED, e.getMessage());
    }

    @ExceptionHandler(ModelUnavailableException.class)
    ResponseEntity<ErrorResponse> modelUnavailable(ModelUnavailableException e) {
        log.warn("Modelo no disponible: {}", e.getMessage());
        return build(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.MODEL_UNAVAILABLE, e.getMessage());
    }

    /**
     * El mensaje de AgentExecutionException puede traer texto interno del proveedor (por ejemplo el cuerpo de la
     * respuesta de Ollama): se registra en el log y al cliente solo le llega un mensaje genérico.
     */
    @ExceptionHandler(AgentExecutionException.class)
    ResponseEntity<ErrorResponse> agentFailure(AgentExecutionException e) {
        log.error("Fallo del agente", e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.AGENT_EXECUTION_ERROR,
                "El agente no pudo completar la consulta. Revisa el registro de la aplicación.");
    }

    /**
     * Red de seguridad: ninguna respuesta de error debe salir con el formato por defecto de Spring ni exponer
     * detalles internos. Los errores de Spring MVC que traen su propio estado conservan ese estado.
     */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception e) {
        if (e instanceof org.springframework.web.ErrorResponse mvc) {
            HttpStatusCode status = mvc.getStatusCode();
            return ResponseEntity.status(status).body(ErrorResponse.of(ErrorCode.HTTP_ERROR,
                    "La petición no pudo procesarse (HTTP " + status.value() + ")"));
        }
        log.error("Error no previsto", e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                "Ocurrió un error interno. Revisa el registro de la aplicación.");
    }

    /**
     * La misma traducción para quien responde fuera de una petición normal (un flujo SSE ya empezó a responder 200 y no puede
     * cambiar el estado): devuelve el estado y el cuerpo que habría tenido el error.
     */
    public ResponseEntity<ErrorResponse> translate(Exception e) {
        if (e instanceof ModelBusyException busy) return modelBusy(busy);
        if (e instanceof ModelNotAllowedException na) return modelNotAllowed(na);
        if (e instanceof ModelUnavailableException mu) return modelUnavailable(mu);
        if (e instanceof AgentExecutionException ae) return agentFailure(ae);
        if (e instanceof DomainException de) return businessRule(de);
        return unexpected(e);
    }

    private static ResponseEntity<ErrorResponse> build(HttpStatus status, ErrorCode code, String message) {
        return ResponseEntity.status(status).body(ErrorResponse.of(code, message));
    }
}
