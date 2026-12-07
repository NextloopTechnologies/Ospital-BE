package com.nextloop.ospital.leads.internal.web;

import com.nextloop.ospital.leads.internal.intake.LeadIntakeKeyVerifier;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Checks the website key before the body is read or validated, like the PoC's guard: a missing or
 * wrong key is always 401 whatever the body contains.
 */
@Configuration
class LeadKeyInterceptor implements WebMvcConfigurer, HandlerInterceptor {
  static final String KEY_HEADER = "x-leads-key";

  private final LeadIntakeKeyVerifier keyVerifier;

  LeadKeyInterceptor(LeadIntakeKeyVerifier keyVerifier) {
    this.keyVerifier = keyVerifier;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(this).addPathPatterns("/v1/leads");
  }

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {
    if ("POST".equals(request.getMethod())) {
      keyVerifier.verify(request.getHeader(KEY_HEADER));
    }
    return true;
  }
}
