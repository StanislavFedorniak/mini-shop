package com.minishop.payment.gateway;

public record CheckoutLineItem(String name, long unitAmount, int quantity) {
}
