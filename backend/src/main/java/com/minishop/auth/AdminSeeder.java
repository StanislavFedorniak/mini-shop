package com.minishop.auth;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import com.minishop.user.UserService;

@Component
@EnableConfigurationProperties(AdminProperties.class)
public class AdminSeeder implements ApplicationRunner {

	private final UserService userService;

	private final AdminProperties properties;

	public AdminSeeder(UserService userService, AdminProperties properties) {
		this.userService = userService;
		this.properties = properties;
	}

	@Override
	public void run(ApplicationArguments args) {
		userService.createAdminIfMissing(properties.email(), properties.password());
	}

}
