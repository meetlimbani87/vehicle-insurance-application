package com.insurance.vehicle.modules.payment.service;

import com.insurance.vehicle.modules.payment.dto.PaymentResponse;
import com.insurance.vehicle.modules.policy.entity.Policy;
import com.insurance.vehicle.modules.user.entity.User;

import java.time.LocalDate;
import java.util.List;

public interface PaymentService {
    List<PaymentResponse> getPayments(User currentUser);

    void generatePaymentSchedule(Policy policy, String interval, LocalDate firstPaymentDate);
}
