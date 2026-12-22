package com.minishop.product;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minishop.common.PageResponse;
import com.minishop.common.error.BadRequestException;
import com.minishop.common.error.NotFoundException;
import com.minishop.common.error.PreconditionFailedException;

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
	public VersionedProduct get(Long id) {
		return versioned(findActive(id));
	}

	@Transactional(readOnly = true)
	public Map<Long, ProductSnapshot> findActiveByIds(Collection<Long> ids) {
		return repository.findAllByIdInAndArchivedFalse(ids).stream()
				.collect(Collectors.toMap(Product::getId, ProductSnapshot::from));
	}

	@Transactional
	public VersionedProduct create(ProductRequest request) {
		Product product = repository.save(new Product(request.name().strip(), description(request),
				request.price(), request.stock()));
		return versioned(product);
	}

	@Transactional
	public VersionedProduct update(Long id, long expectedVersion, ProductRequest request) {
		Product product = findActive(id);
		if (product.getVersion() != expectedVersion) {
			throw new PreconditionFailedException("Product has been modified since it was read");
		}
		product.update(request.name().strip(), description(request), request.price(), request.stock());
		return versioned(repository.saveAndFlush(product));
	}

	@Transactional
	public boolean decreaseStock(Map<Long, Integer> quantities) {
		List<Product> locked = repository.findAllByIdForUpdate(quantities.keySet());
		if (locked.size() != quantities.size()
				|| locked.stream().anyMatch(p -> quantities.get(p.getId()) > p.getStock())) {
			return false;
		}
		locked.forEach(p -> p.decreaseStock(quantities.get(p.getId())));
		return true;
	}

	@Transactional
	public void archive(Long id) {
		findActive(id).archive();
	}

	private Product findActive(Long id) {
		return repository.findByIdAndArchivedFalse(id)
				.orElseThrow(() -> new NotFoundException("Product not found"));
	}

	private VersionedProduct versioned(Product product) {
		return new VersionedProduct(ProductResponse.from(product, shop.currency()), product.getVersion());
	}

	private static String description(ProductRequest request) {
		return request.description() == null ? "" : request.description().strip();
	}

}
