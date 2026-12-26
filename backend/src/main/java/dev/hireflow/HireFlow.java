package dev.hireflow;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@SpringBootApplication
public class HireFlow {
    public static void main(String[] args) {
        SpringApplication.run(HireFlow.class, args);
    }

    @Bean
    InMemoryUserDetailsManager recruiter(@Value("${hireflow.password}") String password) {
        if (password.length() < 16 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("HIRING_PASSWORD must be at least 16 characters and at most 72 bytes");
        }
        return new InMemoryUserDetailsManager(User.withUsername("recruiter")
                .password("{bcrypt}" + new BCryptPasswordEncoder().encode(password))
                .roles("RECRUITER").build());
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, @Value("${hireflow.origin}") String origin) throws Exception {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(origin));
        config.setAllowedMethods(List.of("GET", "POST", "PATCH"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource cors = new UrlBasedCorsConfigurationSource();
        cors.registerCorsConfiguration("/api/**", config);
        return http.cors(c -> c.configurationSource(cors))
                .csrf(c -> c.disable()) // The client explicitly supplies Authorization and uses no cookies.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .authorizeHttpRequests(a -> a.requestMatchers("/api/health").permitAll()
                        .anyRequest().hasRole("RECRUITER"))
                .httpBasic(Customizer.withDefaults()).build();
    }
}
