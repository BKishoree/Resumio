package com.codeb.filer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan("com.codeb.filer.config")
public class FilerApplication {

	public static void main(String[] args) {
		SpringApplication.run(FilerApplication.class, args);
	}

}
