package com.affiliateLink;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import com.affiliateLink.support.PostgresTestConfig;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@Import(PostgresTestConfig.class)
@ActiveProfiles("test")
class AffiliatelinkApplicationTests {

	@Test
	void contextLoads() {
	}
}