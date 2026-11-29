package com.insurance.vehicle.modules.payment.mapper;

import com.insurance.vehicle.modules.payment.dto.PaymentResponse;
import com.insurance.vehicle.modules.payment.entity.PaymentSchedule;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class PaymentMapper {
    public PaymentResponse toResponse(PaymentSchedule schedule) {
        return new PaymentResponse(
                schedule.getId().toString(),
                schedule.getPolicy().getId().toString(),
                schedule.getPolicy().getPolicyNumber(),
                schedule.getAmount(),
                schedule.getDueDate().toString(),
                schedule.getPaidDate() != null ? schedule.getPaidDate().toString() : null,
                displayStatus(schedule),
                schedule.getReceiptNo(),
                schedule.getPaymentInterval()
        );
    }

    private String displayStatus(PaymentSchedule schedule) {
        if ("Pending".equals(schedule.getStatus()) && schedule.getDueDate().isBefore(LocalDate.now())) {
            return "Overdue";
        }
        return schedule.getStatus();
    }
}
