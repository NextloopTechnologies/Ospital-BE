package com.nextloop.ospital.platform.web;

import com.nextloop.ospital.platform.error.ErrorBody;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * The PoC's CORS rule: an exact allow-list of origins from the environment. A request without an
 * Origin header (curl, servers, mobile apps) is always fine. A browser origin that is not on the
 * list is refused with 403 (the PoC answered 500). The service's own address always counts as
 * allowed, so Swagger UI served by the service works. Runs before security, so a preflight needs no
 * login.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class CorsAllowListFilter extends OncePerRequestFilter {
  private static final Logger log = LoggerFactory.getLogger(CorsAllowListFilter.class);
  private static final String METHODS = "GET,HEAD,PUT,PATCH,POST,DELETE";

  private final List<String> allowed;
  private final JsonMapper mapper;

  CorsAllowListFilter(CorsProperties properties, JsonMapper mapper) {
    this.allowed = properties.origins();
    this.mapper = mapper;
    log.info("CORS allow-list: {}", allowed.isEmpty() ? "no browser origin" : allowed);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String origin = request.getHeader(HttpHeaders.ORIGIN);
    if (origin == null) {
      chain.doFilter(request, response);
      return;
    }
    if (isOwnOrigin(request, origin)) {
      chain.doFilter(request, response);
      return;
    }
    if (!allowed.contains(origin)) {
      response.setStatus(HttpStatus.FORBIDDEN.value());
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      mapper.writeValue(
          response.getOutputStream(),
          new ErrorBody(403, "Origin " + origin + " not allowed by CORS", "Forbidden", null));
      return;
    }
    response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin);
    response.addHeader(HttpHeaders.VARY, HttpHeaders.ORIGIN);
    response.setHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "X-Request-Id");
    boolean preflight =
        HttpMethod.OPTIONS.matches(request.getMethod())
            && request.getHeader(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD) != null;
    if (preflight) {
      response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS);
      response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, METHODS);
      String headers = request.getHeader(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS);
      if (headers != null) {
        response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, headers);
      }
      response.setStatus(HttpStatus.NO_CONTENT.value());
      return;
    }
    chain.doFilter(request, response);
  }

  /** Same scheme, host and port as the request itself (a page served by this service). */
  private static boolean isOwnOrigin(HttpServletRequest request, String origin) {
    int port = request.getServerPort();
    boolean standard =
        ("http".equals(request.getScheme()) && port == 80)
            || ("https".equals(request.getScheme()) && port == 443);
    String own =
        request.getScheme() + "://" + request.getServerName() + (standard ? "" : ":" + port);
    return own.equalsIgnoreCase(origin);
  }
}
