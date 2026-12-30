package com.codeb.resumio;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan("com.codeb.resumio.config")
public class ResumioApplication {

	public static void main(String[] args) {
		SpringApplication.run(ResumioApplication.class, args);
	}

}
