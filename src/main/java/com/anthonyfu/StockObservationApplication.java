package com.anthonyfu;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class StockObservationApplication {

	public static void main(String[] args) {
		SpringApplication.run(StockObservationApplication.class, args);
	}

}
