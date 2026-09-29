package com.localagent.adapter.in.http.dto.response;

import java.util.List;

public record RestockOrderListResponse(List<RestockOrderResponse> orders) {
}
