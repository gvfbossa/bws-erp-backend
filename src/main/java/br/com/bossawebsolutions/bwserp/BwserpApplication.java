package br.com.bossawebsolutions.bwserp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BwserpApplication {

    public static void main(String[] args) {
        SpringApplication.run(BwserpApplication.class, args);
    }
}
