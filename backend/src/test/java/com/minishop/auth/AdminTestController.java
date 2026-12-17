package com.minishop.auth;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AdminTestController {

	@GetMapping("/test/admin")
	@PreAuthorize("hasRole('ADMIN')")
	String admin() {
		return "ok";
	}

}
