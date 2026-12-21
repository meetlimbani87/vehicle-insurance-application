package com.insurance.vehicle.modules.policy.service;

import com.insurance.vehicle.modules.policy.dto.PolicyCreateRequest;
import com.insurance.vehicle.modules.policy.dto.PolicyResponse;
import com.insurance.vehicle.modules.user.entity.User;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

public interface PolicyService {
    List<PolicyResponse> getPoliciesForUser(UUID userId);

    PolicyResponse getPolicyById(UUID id, UUID userId);

    PolicyResponse createPolicy(User owner, PolicyCreateRequest request, String ipAddress);

    PolicyResponse uploadDocuments(UUID id, User currentUser, List<MultipartFile> files);
}
