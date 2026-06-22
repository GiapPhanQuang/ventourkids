package com.ventourkids;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class VentourKidsApplicationTests {

	@Test
	void applicationMainIsAvailable() {
		assertDoesNotThrow(() -> VentourKidsApplication.class.getDeclaredMethod("main", String[].class));
	}

}
