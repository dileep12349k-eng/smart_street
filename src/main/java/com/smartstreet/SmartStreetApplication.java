package com.smartstreet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;

@SpringBootApplication
public class SmartStreetApplication {
    public static void main(String[] args) {
        SpringApplication.run(SmartStreetApplication.class, args);
    }

    @Bean
    BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    CommandLineRunner seedAdmins(
            JdbcTemplate jdbc,
            BCryptPasswordEncoder encoder,
            @Value("${app.admin1.email}") String email1,
            @Value("${app.admin1.password}") String password1,
            @Value("${app.admin2.email}") String email2,
            @Value("${app.admin2.password}") String password2) {
        return args -> {
            seedAdmin(jdbc, encoder, "Administrator 1", email1, password1);
            seedAdmin(jdbc, encoder, "Administrator 2", email2, password2);
        };
    }

    private void seedAdmin(JdbcTemplate jdbc, BCryptPasswordEncoder encoder,
                           String name, String email, String password) {
        Integer count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM admins WHERE email = ?", Integer.class, email);
        if (count == null || count == 0) {
            jdbc.update("INSERT INTO admins(full_name,email,password_hash) VALUES(?,?,?)",
                name, email, encoder.encode(password));
        }
    }
}
