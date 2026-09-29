package com.localagent.adapter.in.http.dto.response;

public record AgentStatusResponse(String status, String model, String runtime, boolean local,
                                  boolean internetRequired, String detail) {
}
