package com.bluemoon.auth.config;

import com.bluemoon.auth.repository.UserRepository;
import com.bluemoon.auth.security.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            JwtService jwtService,
            UserRepository userRepository) throws Exception {

        OncePerRequestFilter jwtFilter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(
                    HttpServletRequest request,
                    HttpServletResponse response,
                    FilterChain filterChain) throws ServletException, IOException {

                String header = request.getHeader("Authorization");
                if (header != null && header.startsWith("Bearer ")) {
                    String token = header.substring(7);
                    try {
                        String username = jwtService.extractUsername(token);
                        userRepository.findByUsername(username)
                                .filter(u -> u.isActive() && jwtService.isTokenValid(token, u.getUsername()))
                                .ifPresent(user -> {
                                    var auth = new UsernamePasswordAuthenticationToken(
                                            user.getUsername(),
                                            null,
                                            List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))
                                    );
                                    SecurityContextHolder.getContext().setAuthentication(auth);
                                });
                    } catch (Exception ignored) {
                        SecurityContextHolder.clearContext();
                    }
                }
                filterChain.doFilter(request, response);
            }
        };

        http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/register").permitAll()
                // Spring forwards errors (404, 403...) to /error. Without this the real status is hidden behind a 401.
                .requestMatchers("/error").permitAll()
                // Only BQT_ADMIN may create, change or delete fee items. Reading them and
                // recording payments are open to every signed-in BQT member.
                .requestMatchers(HttpMethod.POST, "/api/v1/fee-items/**").hasRole("BQT_ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/fee-items/**").hasRole("BQT_ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/fee-items/**").hasRole("BQT_ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/fee-items/**").hasRole("BQT_ADMIN")
                // Removing a household's collection is also an admin action; recording payments is open to all members.
                .requestMatchers(HttpMethod.DELETE, "/api/v1/fee-collections/**").hasRole("BQT_ADMIN")
                // Residents module: everyone signed in may read, only the admin may change data
                .requestMatchers(HttpMethod.POST, "/api/v1/apartments/**", "/api/v1/households/**", "/api/v1/residents/**").hasRole("BQT_ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/apartments/**", "/api/v1/households/**", "/api/v1/residents/**").hasRole("BQT_ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/apartments/**", "/api/v1/households/**", "/api/v1/residents/**").hasRole("BQT_ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/apartments/**", "/api/v1/households/**", "/api/v1/residents/**").hasRole("BQT_ADMIN")
                // v2.0 (vehicles, parking fee, electricity/water/internet): everyone signed in may read, only the admin may change data
                .requestMatchers(HttpMethod.POST, "/api/v1/vehicles/**", "/api/v1/utilities/**").hasRole("BQT_ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/vehicles/**", "/api/v1/utilities/**").hasRole("BQT_ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/vehicles/**", "/api/v1/utilities/**").hasRole("BQT_ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/vehicles/**", "/api/v1/utilities/**").hasRole("BQT_ADMIN")
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins}") String allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(allowedOrigins.split(",")));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}