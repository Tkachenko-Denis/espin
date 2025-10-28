package org.acme.spin.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SpinView(UUID id, int cellIndex, String productName, String deviceId, OffsetDateTime createdAt) {}
