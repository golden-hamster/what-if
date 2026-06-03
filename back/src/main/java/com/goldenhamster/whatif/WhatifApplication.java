package com.goldenhamster.whatif;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@EnableJpaAuditing
@SpringBootApplication
public class WhatifApplication {

	public static void main(String[] args) {
		SpringApplication.run(WhatifApplication.class, args);
	}

}
