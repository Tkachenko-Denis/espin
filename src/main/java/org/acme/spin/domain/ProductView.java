package org.acme.spin.domain;

import java.time.OffsetDateTime;

public record ProductView(long id, int cellIndex, String name, int qty, OffsetDateTime updatedAt) {}
