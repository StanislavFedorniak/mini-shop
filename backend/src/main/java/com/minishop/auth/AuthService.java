package com.minishop.auth;

import org.springframework.stereotype.Service;

import com.minishop.user.UserResponse;
import com.minishop.user.UserService;

@Service
public class AuthService {

	private final UserService userService;

	private final JwtService jwtService;

	public AuthService(UserService userService, JwtService jwtService) {
		this.userService = userService;
		this.jwtService = jwtService;
	}

	public UserResponse register(RegisterRequest request) {
		return userService.register(request.email(), request.password());
	}

	public TokenResponse login(LoginRequest request) {
		return jwtService.issue(userService.authenticate(request.email(), request.password()));
	}

}
