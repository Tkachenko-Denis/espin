package org.acme.spin.controller;

import org.acme.spin.domain.SpinResponse;
import org.acme.spin.domain.SpinResult;
import org.acme.spin.service.SpinService;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping(path = "/api/v1", produces = MediaType.APPLICATION_JSON_VALUE)
public class SpinController {

    private final SpinService service;

    public SpinController(SpinService service) {
        this.service = service;
    }

    @PostMapping("/spin")
    public ResponseEntity<SpinResponse> spin(
            @RequestHeader("X-Idempotency-Key") @NotBlank String spinIdRaw,
            @RequestHeader(value = "X-Device", required = false) String deviceId) {

        UUID spinId;
        try {
            spinId = UUID.fromString(spinIdRaw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("X-Idempotency-Key must be a UUID");
        }

        SpinResult r = service.spin(spinId, deviceId);
        return ResponseEntity.ok(new SpinResponse(
                r.spinId().toString(),
                r.cellIndex(),
                r.productName(),
                r.qtyAfter()
        ));
    }
}
