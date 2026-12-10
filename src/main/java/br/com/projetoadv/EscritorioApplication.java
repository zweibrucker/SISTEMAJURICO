package br.com.projetoadv;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class EscritorioApplication {

	public static void main(String[] args) {
		SpringApplication.run(EscritorioApplication.class, args);
	}

}
