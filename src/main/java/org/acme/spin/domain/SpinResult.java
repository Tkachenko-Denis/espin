package org.acme.spin.domain;

import java.util.UUID;

public record SpinResult(UUID spinId, int cellIndex, String productName, int qtyAfter) {}