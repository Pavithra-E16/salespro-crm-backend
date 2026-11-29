package com.salespro.crm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * SalesPro CRM backend entry point.
 *
 * ConfigurationPropertiesScan picks up JwtProperties so the app.jwt.*
 * settings are bound and validated at startup.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class SalesproCrmBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(SalesproCrmBackendApplication.class, args);
	}

}
