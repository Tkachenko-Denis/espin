package org.acme.spin.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Configuration
public class SecurityConfigProd {

    // ---------- Users / Password encoder ----------
    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public UserDetailsService users(@Value("${admin.user}") String user,
                                    @Value("${admin.password}") String pass) {
        UserDetails admin = User.withUsername(user)
                .password(pass)         // {noop}... или {bcrypt}...
                .roles("ADMIN")
                .build();
        return new InMemoryUserDetailsManager(admin);
    }

    // ---------- Single chain for all endpoints ----------
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   ApiKeyFilter apiKeyFilter) throws Exception {
        http.csrf(csrf -> csrf.disable());

        // Авторизация по маршрутам (Security 6.x DSL)
        http.authorizeHttpRequests(auth -> auth
                // Actuator health — публично
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                // Admin & остальные actuator — только ADMIN
                .requestMatchers("/internal/**", "/actuator/**").hasRole("ADMIN")
                // Публичный API для устройств — требуется роль DEVICE (даёт наш фильтр по X-Api-Key)
                .requestMatchers("/api/v1/spin").hasRole("DEVICE")
                // Всё прочее закрыто
                .anyRequest().denyAll()
        );

        // Basic — для админских ручек и actuator (устройства им не пользуются)
        http.httpBasic(Customizer.withDefaults());

        // Фильтр X-Api-Key вставляем ПЕРЕД стандартной аутентификацией
        http.addFilterBefore(apiKeyFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    // ---------- API key filter (только для /api/**) ----------
    @Bean
    public ApiKeyFilter apiKeyFilter(@Value("${api.device.key}") String expectedKey) {
        return new ApiKeyFilter(expectedKey);
    }

    static class ApiKeyFilter extends OncePerRequestFilter {
        private final String expectedKey;
        private final AntPathMatcher ant = new AntPathMatcher();

        ApiKeyFilter(String expectedKey) {
            this.expectedKey = expectedKey;
        }

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            String path = request.getRequestURI();
            // фильтруем только API-ручки (можно сузить до /api/v1/spin)
            return !(ant.match("/api/**", path));
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request,
                                        HttpServletResponse response,
                                        FilterChain chain) throws ServletException, IOException {
            String key = request.getHeader("X-Api-Key");
            if (!StringUtils.hasText(key) || !key.equals(expectedKey)) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write("{\"code\":\"unauthorized\",\"message\":\"Missing or invalid X-Api-Key\"}");
                return;
            }
            // Аутентифицируем как "устройство" с ролью DEVICE
            var auth = new UsernamePasswordAuthenticationToken(
                    "device", "N/A", List.of(new SimpleGrantedAuthority("ROLE_DEVICE")));
            org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);

            chain.doFilter(request, response);
        }
    }
}
