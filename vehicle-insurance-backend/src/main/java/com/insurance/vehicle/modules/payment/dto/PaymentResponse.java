package com.insurance.vehicle.modules.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse {
    private String id;
    private String policyId;
    private String policyNumber;
    private int amount;
    private String dueDate;
    private String paidDate;
    private String status;
    private String receiptNo;
    private String interval;
}
