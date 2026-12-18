package dev.forkful;

import org.springframework.boot.SpringApplication;

public class TestForkfulApplication {

	public static void main(String[] args) {
		SpringApplication.from(ForkfulApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
