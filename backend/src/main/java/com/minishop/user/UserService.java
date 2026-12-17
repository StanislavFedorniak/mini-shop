package com.minishop.user;

import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minishop.common.error.ConflictException;
import com.minishop.common.error.NotFoundException;

@Service
public class UserService {

	private static final String EMAIL_TAKEN = "Email is already registered";

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final String dummyHash;

	public UserService(UserRepository users, PasswordEncoder passwordEncoder) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
	}

	@Transactional
	public UserResponse register(String email, String rawPassword) {
		return create(email, rawPassword, Role.CUSTOMER);
	}

	@Transactional
	public void createAdminIfMissing(String email, String rawPassword) {
		if (!users.existsByEmail(normalize(email))) {
			create(email, rawPassword, Role.ADMIN);
		}
	}

	@Transactional(readOnly = true)
	public UserResponse authenticate(String email, String rawPassword) {
		User user = users.findByEmail(normalize(email)).orElse(null);
		String hash = user != null ? user.getPasswordHash() : dummyHash;
		boolean matches = passwordEncoder.matches(rawPassword, hash);
		if (user == null || !matches) {
			throw new BadCredentialsException("Invalid email or password");
		}
		return UserResponse.from(user);
	}

	@Transactional(readOnly = true)
	public UserResponse getById(Long id) {
		return users.findById(id).map(UserResponse::from)
				.orElseThrow(() -> new NotFoundException("User not found"));
	}

	private UserResponse create(String email, String rawPassword, Role role) {
		String normalized = normalize(email);
		if (users.existsByEmail(normalized)) {
			throw new ConflictException(EMAIL_TAKEN);
		}
		try {
			User saved = users.saveAndFlush(new User(normalized, passwordEncoder.encode(rawPassword), role));
			return UserResponse.from(saved);
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictException(EMAIL_TAKEN);
		}
	}

	private static String normalize(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

}
