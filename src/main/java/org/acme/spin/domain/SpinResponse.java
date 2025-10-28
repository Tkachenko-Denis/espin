package org.acme.spin.domain;

public record SpinResponse(String spinId, int cellIndex, String productName, int qtyAfter) {}
