package com.minishop.product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {

	Page<Product> findByArchivedFalseAndNameContainingIgnoreCase(String name, Pageable pageable);

	Optional<Product> findByIdAndArchivedFalse(Long id);

	List<Product> findAllByIdInAndArchivedFalse(Collection<Long> ids);

}
