package com.minishop.payment;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.minishop.payment.gateway.PaymentProvider;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	Optional<Payment> findByOrderIdAndStatus(Long orderId, PaymentStatus status);

	Optional<Payment> findByProviderAndProviderSessionId(PaymentProvider provider, String providerSessionId);

	long countByOrderId(Long orderId);

}
