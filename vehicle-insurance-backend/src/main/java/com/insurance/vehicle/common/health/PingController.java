package com.insurance.vehicle.common.health;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lightweight liveness check for uptime pingers and the host's health check.
 * Deliberately does NOT touch the database, so pinging it never keeps a scale-to-zero
 * database awake.
 */
@RestController
public class PingController {

    @GetMapping("/ping")
    public String ping() {
        return "ok";
    }
}
