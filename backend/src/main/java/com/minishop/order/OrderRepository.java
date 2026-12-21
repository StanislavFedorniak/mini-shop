package com.minishop.order;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrderRepository extends JpaRepository<Order, Long> {

	String SUMMARY_SELECT = """
			select new com.minishop.order.OrderSummary(o.id, o.userId, o.status, o.total, o.currency,
				size(o.items), o.createdAt)
			from Order o
			""";

	String NEWEST_FIRST = " order by o.createdAt desc, o.id desc";

	@EntityGraph(attributePaths = "items")
	Optional<Order> findByIdAndUserId(Long id, Long userId);

	@EntityGraph(attributePaths = "items")
	Optional<Order> findWithItemsById(Long id);

	@Query(value = SUMMARY_SELECT + " where o.userId = :userId" + NEWEST_FIRST,
			countQuery = "select count(o) from Order o where o.userId = :userId")
	Page<OrderSummary> findSummariesByUserId(Long userId, Pageable pageable);

	@Query(value = SUMMARY_SELECT + NEWEST_FIRST, countQuery = "select count(o) from Order o")
	Page<OrderSummary> findAllSummaries(Pageable pageable);

}
