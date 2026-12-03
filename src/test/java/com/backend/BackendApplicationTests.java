package com.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
	"app.auth.initialization-enabled=false",
	"app.db.initialization-enabled=false"
})
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
