package com.liteoss.object.dto;

import java.util.List;

public record ObjectPage(List<ObjectResponse> items, Long nextBefore) {
}
