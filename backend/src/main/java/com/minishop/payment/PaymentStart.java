package com.minishop.payment;

public record PaymentStart(long orderId, PaymentResponse payment, boolean created) {
}
