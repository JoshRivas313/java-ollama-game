package com.localagent.agent.dto;

public record AgentStatusResponse(String status, String model, String runtime, boolean local,
                                  boolean internetRequired, String detail) {
}
