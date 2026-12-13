package com.nextloop.ospital.platform.security;

import com.nextloop.ospital.platform.error.SecurityErrorHandlers;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Stateless chain. Authentication (JWT) arrives with the identity module; permissions are checked
 * with {@code @PreAuthorize("hasAuthority('LEAD_LIST')")} on controller methods.
 */
@Configuration
@EnableMethodSecurity
class SecurityConfig {
  @Bean
  SecurityFilterChain filterChain(
      HttpSecurity http,
      SecurityErrorHandlers errors,
      @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings,
      ObjectProvider<TokenAuthenticator> tokens)
      throws Exception {
    return http.csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .addFilterBefore(new BearerTokenFilter(tokens), UsernamePasswordAuthenticationFilter.class)
        .exceptionHandling(e -> e.authenticationEntryPoint(errors).accessDeniedHandler(errors))
        .authorizeHttpRequests(
            a ->
                a.requestMatchers("/actuator/health/**", "/v1/system/info")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/v1/leads", "/v1/auth/login")
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.GET,
                        "/openapi.json",
                        "/openapi.json/**",
                        "/api-docs",
                        "/api-docs/**",
                        "/swagger-ui/**")
                    .permitAll()
                    .anyRequest()
                    .access(new UnmatchedRouteAuthorization(mappings)))
        .build();
  }
}
