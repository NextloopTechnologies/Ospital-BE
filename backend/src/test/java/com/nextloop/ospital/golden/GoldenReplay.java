package com.nextloop.ospital.golden;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Replays calls recorded from the NestJS PoC (test/golden/recordings) against this service and
 * reports every difference in status or body. Ids and timestamps are normalised; ids returned by
 * create calls are mapped to the new ids so later calls can refer to them.
 */
public class GoldenReplay {
  private static final Pattern UUID =
      Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
  private static final Pattern CLAIM_REF = Pattern.compile("CLM-\\d{5}");
  private static final Pattern TS =
      Pattern.compile("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d(\\.\\d+)?Z");

  private final JsonMapper mapper = JsonMapper.builder().build();
  private final MockMvc mvc;
  private final Map<String, List<String>> authorities;
  private final Map<String, String> headerValues;
  private final Map<String, String> idMap = new HashMap<>();
  private final Map<String, String> tokens = new HashMap<>();
  private java.util.function.Consumer<String> afterEach = id -> {};
  private Map<String, String> loginEmails = Map.of();
  private String loginPassword;

  /**
   * @param authorities recorded caller ("admin", "hospA", ...) to granted authorities; callers not
   *     listed are anonymous
   * @param headerValues replacement for masked header values such as {@code {{LEADS_KEY}}}
   */
  public GoldenReplay(
      MockMvc mvc, Map<String, List<String>> authorities, Map<String, String> headerValues) {
    this.mvc = mvc;
    this.authorities = authorities;
    this.headerValues = headerValues;
  }

  /**
   * Callers named here log in for real (POST /v1/auth/login) on first use instead of being mocked.
   *
   * @param emails recorded caller ("admin", "hospA", ...) to login email
   */
  public GoldenReplay withRealLogins(Map<String, String> emails, String password) {
    this.loginEmails = emails;
    this.loginPassword = password;
    return this;
  }

  /** Runs after each replayed recording; the argument is the recording id. */
  public GoldenReplay afterEach(java.util.function.Consumer<String> hook) {
    this.afterEach = hook;
    return this;
  }

  public static Path recordingsDir() {
    return Path.of(System.getProperty("golden.dir", "../test/golden/recordings"));
  }

  /** Replays recordings whose name starts with the prefix, in recorded order. */
  public List<String> replay(String namePrefix) throws Exception {
    return replayWhere(namePrefix, rec -> rec.get("name").asString().startsWith(namePrefix));
  }

  /** Replays the recordings the filter accepts, in recorded order. */
  public List<String> replayWhere(String group, Predicate<JsonNode> filter) throws Exception {
    String namePrefix = group;
    List<String> differences = new ArrayList<>();
    List<Path> files;
    try (Stream<Path> s = Files.list(recordingsDir())) {
      files =
          s.filter(p -> p.getFileName().toString().matches("\\d{3}-.*\\.json")).sorted().toList();
    }
    int replayed = 0;
    for (Path file : files) {
      JsonNode rec = mapper.readTree(Files.readString(file));
      String name = rec.get("name").asString();
      if (!filter.test(rec)) {
        continue;
      }
      replayed++;
      String label = rec.get("id").asString() + " " + name;
      MvcResult result = mvc.perform(buildRequest(rec)).andReturn();
      afterEach.accept(rec.get("id").asString());
      int expectedStatus = rec.get("response").get("status").asInt();
      int actualStatus = result.getResponse().getStatus();
      if (expectedStatus != actualStatus) {
        differences.add(label + ": status " + expectedStatus + " expected, got " + actualStatus);
      }
      String actualBody = result.getResponse().getContentAsString();
      JsonNode expectedBody = rec.get("response").get("body");
      JsonNode actualNode = actualBody.isBlank() ? null : mapper.readTree(actualBody);
      learnIds(expectedBody, actualNode);
      String want = normalise(expectedBody == null ? "" : mapper.writeValueAsString(expectedBody));
      String got = normalise(actualNode == null ? "" : mapper.writeValueAsString(actualNode));
      if (!mapper
          .readTree(want.isEmpty() ? "null" : want)
          .equals(mapper.readTree(got.isEmpty() ? "null" : got))) {
        differences.add(label + ": body differs\n    expected " + want + "\n    actual   " + got);
      }
    }
    System.out.println(
        "GOLDEN-REPLAY prefix="
            + namePrefix
            + " calls="
            + replayed
            + " differences="
            + differences.size());
    if (replayed == 0) {
      differences.add(
          "no recordings found for prefix '"
              + namePrefix
              + "' in "
              + recordingsDir().toAbsolutePath());
    }
    return differences;
  }

  private org.springframework.test.web.servlet.RequestBuilder buildRequest(JsonNode rec)
      throws IOException {
    JsonNode req = rec.get("request");
    String path = req.get("path").asString();
    for (Map.Entry<String, String> e : idMap.entrySet()) {
      path = path.replace(e.getKey(), e.getValue());
    }
    JsonNode form = req.get("form");
    boolean multipart = form != null && form.isObject();
    org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?> b =
        multipart
            ? MockMvcRequestBuilders.multipart(
                HttpMethod.valueOf(req.get("method").asString()), "/v1" + path)
            : MockMvcRequestBuilders.request(
                HttpMethod.valueOf(req.get("method").asString()), "/v1" + path);
    JsonNode query = req.get("query");
    if (query != null && query.isObject()) {
      query
          .properties()
          .forEach(
              en -> {
                List<String> values = new ArrayList<>();
                if (en.getValue().isArray()) {
                  en.getValue().forEach(v -> values.add(v.asString()));
                } else {
                  values.add(en.getValue().asString());
                }
                for (int i = 0; i < values.size(); i++) {
                  String value = values.get(i);
                  for (Map.Entry<String, String> id : idMap.entrySet()) {
                    value = value.replace(id.getKey(), id.getValue());
                  }
                  values.set(i, value);
                }
                b.param(en.getKey(), values.toArray(new String[0]));
              });
    }
    if (multipart) {
      var mp =
          (org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder) b;
      form.properties()
          .forEach(
              en -> {
                if (en.getKey().equals("files")) {
                  for (JsonNode f : en.getValue()) {
                    mp.file(
                        new org.springframework.mock.web.MockMultipartFile(
                            f.get("field").asString(),
                            f.get("name").asString(),
                            f.get("type").asString(),
                            sampleBytes(f.get("type").asString(), f.get("bytes").asInt())));
                  }
                } else {
                  mp.param(en.getKey(), en.getValue().asString());
                }
              });
    }
    JsonNode headers = req.get("headers");
    if (headers != null && headers.isObject()) {
      headers
          .properties()
          .forEach(
              en -> {
                String v = en.getValue().asString();
                b.header(en.getKey(), headerValues.getOrDefault(v, v));
              });
    }
    JsonNode json = req.get("json");
    if (json != null && !json.isNull()) {
      String body = mapper.writeValueAsString(json);
      for (Map.Entry<String, String> e : headerValues.entrySet()) {
        body = body.replace(e.getKey(), e.getValue());
      }
      for (Map.Entry<String, String> e : idMap.entrySet()) {
        body = body.replace(e.getKey(), e.getValue());
      }
      b.contentType(MediaType.APPLICATION_JSON).content(body);
    }
    String as = rec.get("as").isNull() ? null : rec.get("as").asString();
    if (as != null && loginEmails.containsKey(as)) {
      b.header("Authorization", "Bearer " + tokenFor(as));
    } else if (as != null && authorities.containsKey(as)) {
      b.with(
          user(as)
              .authorities(
                  authorities.get(as).stream()
                      .map(a -> (org.springframework.security.core.GrantedAuthority) () -> a)
                      .toList()));
    }
    return b;
  }

  /** Content for a recorded upload: a real small PNG for images, filler bytes otherwise. */
  private static byte[] sampleBytes(String type, int size) {
    if (type.startsWith("image/")) {
      try {
        java.awt.image.BufferedImage image =
            new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
      } catch (IOException e) {
        throw new java.io.UncheckedIOException(e);
      }
    }
    return new byte[Math.max(size, 1)];
  }

  private String tokenFor(String as) {
    return tokens.computeIfAbsent(
        as,
        k -> {
          try {
            String body =
                mapper.writeValueAsString(
                    Map.of("email", loginEmails.get(k), "password", loginPassword));
            MvcResult r =
                mvc.perform(
                        MockMvcRequestBuilders.post("/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andReturn();
            return mapper
                .readTree(r.getResponse().getContentAsString())
                .get("access_token")
                .asString();
          } catch (Exception e) {
            throw new IllegalStateException("replay login failed for " + k, e);
          }
        });
  }

  /** Maps ids the PoC returned to the ids this service returned for the same call. */
  private void learnIds(JsonNode expected, JsonNode actual) {
    if (expected == null || actual == null) {
      return;
    }
    if (expected.isObject() && actual.isObject()) {
      expected.properties().forEach(en -> learnIds(en.getValue(), actual.get(en.getKey())));
    } else if (expected.isArray() && actual.isArray()) {
      for (int i = 0; i < Math.min(expected.size(), actual.size()); i++) {
        learnIds(expected.get(i), actual.get(i));
      }
    } else if (expected.isString() && actual != null && actual.isString()) {
      String e = expected.asString();
      String a = actual.asString();
      if ((UUID.matcher(e).matches() && UUID.matcher(a).matches())
          || (CLAIM_REF.matcher(e).matches() && CLAIM_REF.matcher(a).matches())) {
        idMap.putIfAbsent(e, a);
      }
    }
  }

  private static String normalise(String json) {
    String masked = UUID.matcher(json).replaceAll("<uuid>");
    masked = TS.matcher(masked).replaceAll("<ts>");
    masked = masked.replaceAll("\"access_token\":\"[^\"]*\"", "\"access_token\":\"<token>\"");
    masked = masked.replaceAll("\"https?://[^\"]*\"", "\"<url>\"");
    return normaliseMoney(masked);
  }

  private static final Pattern MONEY =
      Pattern.compile(
          "\"(settlementAmount|actualQuotedAmount|totalBill|totalApproval|tds|deduction|provisionalAmount)\":\"(-?\\d+(?:\\.\\d+)?)\"");

  /** Money is text in the PoC and numeric(14,2) here: 120000 and 120000.00 are the same amount. */
  private static String normaliseMoney(String json) {
    java.util.regex.Matcher m = MONEY.matcher(json);
    StringBuilder out = new StringBuilder();
    while (m.find()) {
      String amount =
          new java.math.BigDecimal(m.group(2))
              .setScale(2, java.math.RoundingMode.HALF_UP)
              .toPlainString();
      m.appendReplacement(out, "\"" + m.group(1) + "\":\"" + amount + "\"");
    }
    m.appendTail(out);
    return out.toString();
  }
}
