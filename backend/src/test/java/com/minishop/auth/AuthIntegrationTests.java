package com.minishop.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.minishop.TestcontainersConfiguration;
import com.minishop.user.UserRepository;
import com.minishop.user.UserService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTests {

	private static final String PASSWORD = "correct-password";

	private static final String TEST_SECRET = "test-secret-test-secret-test-secret-123456";

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	UserService userService;

	@Autowired
	AdminProperties adminProperties;

	@Test
	void register_whenValid_returns201AndStoresOnlyHash() throws Exception {
		String email = uniqueEmail();

		mvc.perform(register(email, PASSWORD))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.email").value(email))
				.andExpect(jsonPath("$.role").value("CUSTOMER"))
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		String hash = users.findByEmail(email).orElseThrow().getPasswordHash();
		assertThat(hash).startsWith("$2").isNotEqualTo(PASSWORD);
	}

	@Test
	void register_whenEmailAlreadyUsedInAnyCase_returns409() throws Exception {
		String email = uniqueEmail();
		mvc.perform(register(email, PASSWORD)).andExpect(status().isCreated());

		assertProblem(mvc.perform(register(email.toUpperCase(Locale.ROOT), PASSWORD))
				.andExpect(status().isConflict()), 409);
	}

	@Test
	void register_whenEmailInvalidOrPasswordShort_returns400WithFieldErrors() throws Exception {
		assertProblem(mvc.perform(register("not-an-email", "short"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[?(@.field=='email')]").exists())
				.andExpect(jsonPath("$.errors[?(@.field=='password')]").exists()), 400);
	}

	@Test
	void login_whenCredentialsValid_returnsTokenThatOpensMe() throws Exception {
		String email = uniqueEmail();
		mvc.perform(register(email, PASSWORD)).andExpect(status().isCreated());

		String token = loginToken(email, PASSWORD);

		mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value(email))
				.andExpect(jsonPath("$.role").value("CUSTOMER"));
	}

	@Test
	void login_whenPasswordWrongOrEmailUnknown_returnsIdentical401() throws Exception {
		String email = uniqueEmail();
		mvc.perform(register(email, PASSWORD)).andExpect(status().isCreated());

		String wrongPassword = mvc.perform(login(email, "wrong-password"))
				.andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
		String unknownEmail = mvc.perform(login(uniqueEmail(), "wrong-password"))
				.andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();

		assertThat(JsonPath.<String>read(wrongPassword, "$.detail"))
				.isEqualTo(JsonPath.<String>read(unknownEmail, "$.detail"));
		assertThat(JsonPath.<String>read(wrongPassword, "$.type"))
				.isEqualTo(JsonPath.<String>read(unknownEmail, "$.type"));
	}

	@Test
	void me_withoutToken_returns401ProblemDetail() throws Exception {
		assertProblem(mvc.perform(get("/api/users/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string("WWW-Authenticate", "Bearer")), 401);
	}

	@Test
	void me_withMalformedForgedOrExpiredToken_returns401() throws Exception {
		mvc.perform(get("/api/users/me").header("Authorization", "Bearer not.a.token"))
				.andExpect(status().isUnauthorized());
		mvc.perform(get("/api/users/me").header("Authorization", "Bearer "
				+ signedToken("another-secret-another-secret-12345", Instant.now().plusSeconds(600))))
				.andExpect(status().isUnauthorized());
		mvc.perform(get("/api/users/me").header("Authorization", "Bearer "
				+ signedToken(TEST_SECRET, Instant.now().minusSeconds(600))))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void adminEndpoint_asCustomer_returns403ProblemDetail() throws Exception {
		String email = uniqueEmail();
		mvc.perform(register(email, PASSWORD)).andExpect(status().isCreated());

		assertProblem(mvc.perform(createProduct(loginToken(email, PASSWORD)))
				.andExpect(status().isForbidden()), 403);
	}

	@Test
	void adminEndpoint_asSeededAdmin_succeeds() throws Exception {
		String token = loginToken(adminProperties.email(), adminProperties.password());

		mvc.perform(createProduct(token))
				.andExpect(status().isCreated());
	}

	@Test
	void adminSeeder_whenRunAgain_doesNotDuplicateAdmin() {
		userService.createAdminIfMissing(adminProperties.email(), adminProperties.password());

		assertThat(users.findAll().stream()
				.filter(u -> u.getEmail().equals(adminProperties.email())).count()).isEqualTo(1);
	}

	private static MockHttpServletRequestBuilder createProduct(String token) {
		return post("/api/products").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Admin check " + UUID.randomUUID() + "\",\"price\":100,\"stock\":1}");
	}

	private static MockHttpServletRequestBuilder register(String email, String password) {
		return credentials("/api/auth/register", email, password);
	}

	private static MockHttpServletRequestBuilder login(String email, String password) {
		return credentials("/api/auth/login", email, password);
	}

	private static MockHttpServletRequestBuilder credentials(String path, String email, String password) {
		return post(path).contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
	}

	private String loginToken(String email, String password) throws Exception {
		MvcResult result = mvc.perform(login(email, password)).andExpect(status().isOk())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.expiresIn").value(900)).andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
	}

	private static String signedToken(String secret, Instant expiresAt) {
		NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
				new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
		JwtClaimsSet claims = JwtClaimsSet.builder().subject("1").issuedAt(expiresAt.minusSeconds(1200))
				.expiresAt(expiresAt).claim("role", "ADMIN").build();
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}

	private static String uniqueEmail() {
		return "user-" + UUID.randomUUID() + "@example.com";
	}

	private void assertProblem(ResultActions result, int status) throws Exception {
		result.andExpect(jsonPath("$.type").isNotEmpty())
				.andExpect(jsonPath("$.title").isNotEmpty())
				.andExpect(jsonPath("$.status").value(status))
				.andExpect(jsonPath("$.detail").isNotEmpty())
				.andExpect(jsonPath("$.instance").isNotEmpty());
	}

}
