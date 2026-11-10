package com.localagent.agent.controller.dto;

public record AgentStatusResponse(String status, String model, String runtime, boolean local,
                                  boolean internetRequired, String detail) {
}
