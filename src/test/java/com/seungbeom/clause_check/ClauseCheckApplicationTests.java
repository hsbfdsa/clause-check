package com.seungbeom.clause_check;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ClauseCheckApplicationTests {

	@Test
	void contextLoads() {
	}

}
