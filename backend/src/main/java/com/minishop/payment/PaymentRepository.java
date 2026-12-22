package com.minishop.payment;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	Optional<Payment> findByOrderIdAndStatus(Long orderId, PaymentStatus status);

	long countByOrderId(Long orderId);

}
