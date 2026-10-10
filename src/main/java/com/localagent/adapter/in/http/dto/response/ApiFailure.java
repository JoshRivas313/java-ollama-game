package com.localagent.adapter.in.http.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/** Un error que no viaja como respuesta HTTP propia (viaja dentro de un evento o de un trabajo): su estado y el cuerpo de siempre. */
@Schema(description = "Estado HTTP que habría tenido el error y su cuerpo habitual")
public record ApiFailure(int status, ErrorResponse body) {
}
