package com.localagent.adapter.in.http.dto.response;

import com.localagent.application.dto.ProductResult;

import java.util.List;

public record ProductListResponse(List<ProductResult> products) {
}
