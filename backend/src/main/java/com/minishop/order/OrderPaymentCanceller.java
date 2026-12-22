package com.minishop.order;

public interface OrderPaymentCanceller {

	void cancelOpenPayment(long orderId);

}
