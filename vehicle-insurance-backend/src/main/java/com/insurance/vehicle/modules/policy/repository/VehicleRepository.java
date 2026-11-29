package com.insurance.vehicle.modules.policy.repository;

import com.insurance.vehicle.modules.policy.entity.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {
    Optional<Vehicle> findByRegistrationNoIgnoreCase(String registrationNo);
}
