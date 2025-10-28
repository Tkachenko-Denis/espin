package org.acme.spin.service;

import org.acme.spin.domain.SpinResult;

import java.util.UUID;

public interface SpinService {
    SpinResult spin(UUID spinId, String deviceId);
}
