package com.minishop.product;

import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minishop.common.PageResponse;
import com.minishop.common.error.BadRequestException;
import com.minishop.common.error.NotFoundException;

@Service
public class ProductService {

	private static final Set<String> SORTABLE = Set.of("id", "name", "price");

	private final ProductRepository repository;

	private final ShopProperties shop;

	public ProductService(ProductRepository repository, ShopProperties shop) {
		this.repository = repository;
		this.shop = shop;
	}

	@Transactional(readOnly = true)
	public PageResponse<ProductResponse> list(String search, Pageable pageable) {
		pageable.getSort().forEach(order -> {
			if (!SORTABLE.contains(order.getProperty())) {
				throw new BadRequestException("Unsupported sort property: " + order.getProperty());
			}
		});
		String term = search == null ? "" : search.strip();
		Page<Product> page = repository.findByArchivedFalseAndNameContainingIgnoreCase(term, pageable);
		return PageResponse.from(page, p -> ProductResponse.from(p, shop.currency()));
	}

	@Transactional(readOnly = true)
	public ProductResponse get(Long id) {
		return repository.findByIdAndArchivedFalse(id)
				.map(p -> ProductResponse.from(p, shop.currency()))
				.orElseThrow(() -> new NotFoundException("Product not found"));
	}

}
