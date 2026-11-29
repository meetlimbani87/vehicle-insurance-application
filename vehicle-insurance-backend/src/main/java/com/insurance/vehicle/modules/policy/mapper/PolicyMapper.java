package com.insurance.vehicle.modules.policy.mapper;

import com.insurance.vehicle.modules.policy.dto.PolicyResponse;
import com.insurance.vehicle.modules.policy.entity.Policy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Component
public class PolicyMapper {
    public PolicyResponse toResponse(Policy policy) {
        return new PolicyResponse(
                policy.getId().toString(),
                policy.getPolicyNumber(),
                policy.getVehicle().getMake(),
                policy.getVehicle().getModel(),
                policy.getVehicle().getYear(),
                policy.getVehicle().getRegistrationNo(),
                policy.getVehicle().getVehicleType(),
                policy.getInsuranceCompany(),
                policy.getCoverageType(),
                policy.getStartDate().toString(),
                policy.getEndDate().toString(),
                policy.getStatus().toDisplayValue(),
                policy.getPremiumAmount(),
                policy.getUser().getName(),
                policy.getNotes(),
                new ArrayList<>(policy.getDocuments())
        );
    }
}
