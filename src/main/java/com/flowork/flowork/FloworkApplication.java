package com.flowork.flowork;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;


@SpringBootApplication
@ConfigurationPropertiesScan
public class FloworkApplication {

	public static void main(String[] args) {

		SpringApplication.run(FloworkApplication.class, args);
	}

}
