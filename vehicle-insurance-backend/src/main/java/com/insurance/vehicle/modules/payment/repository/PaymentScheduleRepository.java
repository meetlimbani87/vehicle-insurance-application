package com.insurance.vehicle.modules.payment.repository;

import com.insurance.vehicle.modules.payment.entity.PaymentSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface PaymentScheduleRepository extends JpaRepository<PaymentSchedule, UUID> {
    List<PaymentSchedule> findAllByPolicy_User_IdOrderByDueDateDesc(UUID userId);

    List<PaymentSchedule> findAllByPolicyId(UUID policyId);

    List<PaymentSchedule> findAllByOrderByDueDateDesc();

    boolean existsByReceiptNoIgnoreCase(String receiptNo);

    List<PaymentSchedule> findAllByStatusAndReminderSentFalseAndDueDateLessThanEqual(String status, LocalDate cutoff);
}
