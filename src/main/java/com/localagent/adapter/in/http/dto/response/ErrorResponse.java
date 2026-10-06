package com.localagent.adapter.in.http.dto.response;

public record ErrorResponse(boolean success, String error, String message) {

    public static ErrorResponse of(ErrorCode code, String message) {
        return new ErrorResponse(false, code.name(), message);
    }
}
