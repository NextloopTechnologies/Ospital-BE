package com.nextloop.ospital.identity.internal.token;

import com.nextloop.ospital.identity.internal.persistence.AppUser;
import com.nextloop.ospital.platform.security.TokenRejectedException;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/** HS256 tokens with {@code sub} (user id), {@code email}, {@code role}; one day by default. */
@Component
public class JwtTokenService {
  private final NimbusJwtEncoder encoder;
  private final NimbusJwtDecoder decoder;
  private final JwtProperties props;

  JwtTokenService(JwtProperties props) {
    this.props = props;
    SecretKey key =
        new SecretKeySpec(props.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
    this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
  }

  public String issue(AppUser user) {
    Instant now = Instant.now();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .subject(user.getId().toString())
            .claim("email", user.getEmail())
            .claim("role", user.getRole().name())
            .issuedAt(now)
            .expiresAt(now.plus(props.ttl()))
            .build();
    return encoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }

  /**
   * @return the user id in the token
   * @throws TokenRejectedException with the PoC (passport-jwt) wording
   */
  public UUID subject(String token) {
    Jwt jwt;
    try {
      jwt = decoder.decode(token);
    } catch (BadJwtException e) {
      throw new TokenRejectedException(reasonOf(e));
    } catch (JwtException e) {
      throw new TokenRejectedException("jwt malformed");
    }
    try {
      return UUID.fromString(jwt.getSubject());
    } catch (RuntimeException e) {
      throw new TokenRejectedException("Unauthorized");
    }
  }

  private static String reasonOf(BadJwtException e) {
    String text = String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.ROOT);
    if (text.contains("expired")) {
      return "jwt expired";
    }
    if (text.contains("signature")) {
      return "invalid signature";
    }
    return "jwt malformed";
  }
}
