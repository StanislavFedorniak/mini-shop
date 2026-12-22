package com.minishop.product;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "products")
public class Product {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String description;

	@Column(nullable = false)
	private long price;

	@Column(nullable = false)
	private int stock;

	@Column(nullable = false)
	private boolean archived;

	@Version
	@Column(nullable = false)
	private long version;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Product() {
	}

	public Product(String name, String description, long price, int stock) {
		this.name = name;
		this.description = description;
		this.price = price;
		this.stock = stock;
		this.createdAt = Instant.now();
		this.updatedAt = this.createdAt;
	}

	public void update(String name, String description, long price, int stock) {
		this.name = name;
		this.description = description;
		this.price = price;
		this.stock = stock;
		this.updatedAt = Instant.now();
	}

	public void decreaseStock(int quantity) {
		if (quantity <= 0) {
			throw new IllegalArgumentException("Quantity must be positive, was " + quantity);
		}
		if (quantity > stock) {
			throw new IllegalStateException("Insufficient stock for product " + id);
		}
		this.stock -= quantity;
		this.updatedAt = Instant.now();
	}

	public void archive() {
		this.archived = true;
		this.updatedAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public long getPrice() {
		return price;
	}

	public int getStock() {
		return stock;
	}

	public boolean isArchived() {
		return archived;
	}

	public long getVersion() {
		return version;
	}

}
