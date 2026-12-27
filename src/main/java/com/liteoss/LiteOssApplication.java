package com.liteoss;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.env.Profiles;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LiteOssApplication {

	public static void main(String[] args) {
		var context = SpringApplication.run(LiteOssApplication.class, args);
		if (context.getEnvironment().acceptsProfiles(Profiles.of("migration"))) {
			context.close();
		}
	}

}
