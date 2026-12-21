package com.insurance.vehicle.modules.payment.service;

import com.insurance.vehicle.common.enums.AuditAction;
import com.insurance.vehicle.common.enums.UserRole;
import com.insurance.vehicle.modules.audit.service.AuditLogService;
import com.insurance.vehicle.modules.notification.service.NotificationService;
import com.insurance.vehicle.modules.payment.dto.PaymentResponse;
import com.insurance.vehicle.modules.payment.entity.PaymentSchedule;
import com.insurance.vehicle.modules.payment.mapper.PaymentMapper;
import com.insurance.vehicle.modules.payment.repository.PaymentScheduleRepository;
import com.insurance.vehicle.modules.policy.entity.Policy;
import com.insurance.vehicle.modules.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class PaymentServiceImpl implements PaymentService {
    private final PaymentScheduleRepository paymentScheduleRepository;
    private final PaymentMapper paymentMapper;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    public PaymentServiceImpl(
            PaymentScheduleRepository paymentScheduleRepository,
            PaymentMapper paymentMapper,
            AuditLogService auditLogService,
            NotificationService notificationService
    ) {
        this.paymentScheduleRepository = paymentScheduleRepository;
        this.paymentMapper = paymentMapper;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentResponse> getPayments(User currentUser) {
        List<PaymentSchedule> schedules = currentUser.getRole() == UserRole.ADMIN
                ? paymentScheduleRepository.findAllByOrderByDueDateDesc()
                : paymentScheduleRepository.findAllByPolicy_User_IdOrderByDueDateDesc(currentUser.getId());
        return schedules.stream().map(paymentMapper::toResponse).toList();
    }

    @Override
    @Transactional
    public void generatePaymentSchedule(Policy policy, String interval, LocalDate firstPaymentDate) {
        int installmentCount = installmentCountFor(interval);
        int totalAmount = policy.getPremiumAmount();
        int baseAmount = totalAmount / installmentCount;
        int remainder = totalAmount - (baseAmount * installmentCount);

        LocalDate dueDate = firstPaymentDate;
        for (int i = 1; i <= installmentCount; i++) {
            boolean isFirst = i == 1;
            int amount = (i == installmentCount) ? baseAmount + remainder : baseAmount;

            PaymentSchedule schedule = PaymentSchedule.builder()
                    .policy(policy)
                    .installmentNumber(i)
                    .amount(amount)
                    .dueDate(dueDate)
                    .paymentInterval(interval)
                    .status(isFirst ? "Paid" : "Pending")
                    .paidDate(isFirst ? policy.getStartDate() : null)
                    .receiptNo(isFirst ? generateReceiptNo() : null)
                    .build();

            PaymentSchedule saved = paymentScheduleRepository.save(schedule);

            if (isFirst) {
                auditLogService.record(policy.getUser(), AuditAction.PAYMENT, "Payment", saved.getId().toString(), null);
                notificationService.notify(policy.getUser(), "payment", "Payment Received",
                        "Payment of \u20b9" + amount + " received for " + policy.getPolicyNumber() + ".", "CreditCard");
            }

            dueDate = advance(dueDate, interval);
        }
    }

    private int installmentCountFor(String interval) {
        return switch (interval) {
            case "monthly" -> 12;
            case "quarterly" -> 4;
            case "half-yearly" -> 2;
            default -> 1;
        };
    }

    private LocalDate advance(LocalDate date, String interval) {
        return switch (interval) {
            case "monthly" -> date.plusMonths(1);
            case "quarterly" -> date.plusMonths(3);
            case "half-yearly" -> date.plusMonths(6);
            default -> date.plusYears(1);
        };
    }

    private String generateReceiptNo() {
        String candidate;
        do {
            int suffix = ThreadLocalRandom.current().nextInt(1000, 100000);
            candidate = "REC-" + suffix;
        } while (paymentScheduleRepository.existsByReceiptNoIgnoreCase(candidate));
        return candidate;
    }
}
