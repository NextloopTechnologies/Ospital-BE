package com.nextloop.ospital.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nextloop.ospital.TestcontainersConfig;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Login, tokens, roles and the user routes. Written from docs/migration/inventory.md (routes 1, 2,
 * 4 to 9) and the PoC recordings; decisions Q4, Q6, Q8 and D5 apply.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, com.nextloop.ospital.FakeStorageConfig.class})
@ActiveProfiles("test")
class IdentityIntegrationTests {
  static final String PW = "secret1";

  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;

  @Value("${hms.security.jwt.secret}")
  String jwtSecret;

  UUID superId;

  @BeforeEach
  void freshUsers() {
    jdbc.sql("delete from hospitals.hospital").update();
    jdbc.sql("delete from identity.app_user").update();
    superId = UUID.randomUUID();
    jdbc.sql(
            "insert into identity.app_user (id, email, password_hash, name, role) values (?, 'sa@test.dev', ?, 'Super', 'SUPER_ADMIN')")
        .params(superId, new BCryptPasswordEncoder(10).encode(PW))
        .update();
  }

  // ---------- helpers

  String login(String email) throws Exception {
    String body =
        mvc.perform(
                post("/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + PW + "\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.access_token");
  }

  ResultActions as(
      String token, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b)
      throws Exception {
    return mvc.perform(b.header("Authorization", "Bearer " + token));
  }

  static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b, String body) {
    return b.contentType(MediaType.APPLICATION_JSON).content(body);
  }

  String createUser(String adminToken, String body) throws Exception {
    String res =
        as(adminToken, json(post("/v1/users"), body))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(res, "$.id");
  }

  String hospitalBody(String email, String name) {
    return "{\"name\":\""
        + name
        + "\",\"email\":\""
        + email
        + "\",\"password\":\""
        + PW
        + "\",\"role\":\"HOSPITAL\",\"hospitalName\":\""
        + name
        + "\",\"rateListFileNames\":[\"hospitals/a.pdf\"]}";
  }

  String managerBody(String email, String hospitalId) {
    return "{\"name\":\"Mgr\",\"email\":\""
        + email
        + "\",\"password\":\""
        + PW
        + "\",\"role\":\"HOSPITAL_MANAGER\",\"hospitalId\":\""
        + hospitalId
        + "\"}";
  }

  // ---------- login

  @Test
  void loginReturns201WithUserAndToken() throws Exception {
    mvc.perform(
            post("/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"SA@test.dev\",\"password\":\"" + PW + "\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.user.id").value(superId.toString()))
        .andExpect(jsonPath("$.user.role").value("SUPER_ADMIN"))
        .andExpect(jsonPath("$.user.hospitalId").value((Object) null))
        .andExpect(jsonPath("$.access_token").isNotEmpty());
  }

  @Test
  void wrongPasswordAndUnknownEmailGiveTheSame401() throws Exception {
    for (String body :
        new String[] {
          "{\"email\":\"sa@test.dev\",\"password\":\"nope\"}",
          "{\"email\":\"nobody@test.dev\",\"password\":\"nope\"}"
        }) {
      mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }
  }

  @Test
  void loginValidatesTheBody() throws Exception {
    mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("email must be an email"))
        .andExpect(jsonPath("$.message[1]").value("password must be a string"));
    mvc.perform(
            post("/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"sa@test.dev\",\"password\":\"x\",\"extra\":1}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("property extra should not exist"));
  }

  // ---------- tokens

  @Test
  void tokenProblemsAreReportedWithPassportWording() throws Exception {
    String good = login("sa@test.dev");
    mvc.perform(get("/v1/users"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("No auth token"));
    as("not-a-token", get("/v1/users"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("jwt malformed"));
    as(good.substring(0, good.length() - 3) + "abc", get("/v1/users"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("invalid signature"));
    as(expiredTokenFor(superId), get("/v1/users"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("jwt expired"));
  }

  @Test
  void aBadTokenIsIgnoredOnPublicRoutes() throws Exception {
    as(
            "junk",
            json(post("/v1/auth/login"), "{\"email\":\"sa@test.dev\",\"password\":\"" + PW + "\"}"))
        .andExpect(status().isCreated());
  }

  @Test
  void tokenOfADeletedUserStopsWorking() throws Exception {
    String admin = login("sa@test.dev");
    String id =
        createUser(
            admin,
            "{\"name\":\"Temp\",\"email\":\"temp@test.dev\",\"password\":\""
                + PW
                + "\",\"role\":\"ADMIN\"}");
    String temp = login("temp@test.dev");
    as(temp, get("/v1/users")).andExpect(status().isOk());
    as(admin, delete("/v1/users/" + id)).andExpect(status().isOk());
    as(temp, get("/v1/users"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Unauthorized"));
  }

  String expiredTokenFor(UUID id) {
    var key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
    var claims =
        JwtClaimsSet.builder()
            .subject(id.toString())
            .issuedAt(Instant.now().minusSeconds(7200))
            .expiresAt(Instant.now().minusSeconds(3600))
            .build();
    return encoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }

  // ---------- create

  @Test
  void adminCreatesHospitalThenManagerAndRulesApply() throws Exception {
    String admin = login("sa@test.dev");
    String hospitalId = createUser(admin, hospitalBody("h@test.dev", "City Care"));
    as(admin, get("/v1/users/" + hospitalId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hospitalName").value("City Care"))
        .andExpect(jsonPath("$.rateListFileNames[0]").value("hospitals/a.pdf"))
        .andExpect(jsonPath("$.hospital").value((Object) null));
    as(admin, json(post("/v1/users"), managerBody("m@test.dev", hospitalId)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.hospital.id").value(hospitalId))
        .andExpect(jsonPath("$.hospital.name").value("City Care"));
    as(admin, json(post("/v1/users"), managerBody("m2@test.dev", hospitalId)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Manager already exists for this hospital"));
    as(admin, json(post("/v1/users"), hospitalBody("H@test.dev", "Other")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Email already in use"));
    // the hospital login points at its own hospital (V7)
    assertThat(
            jdbc.sql("select hospital_id = id from identity.app_user where email = 'h@test.dev'")
                .query(Boolean.class)
                .single())
        .isTrue();
  }

  @Test
  void managerForAnUnknownHospitalIs404() throws Exception {
    String admin = login("sa@test.dev");
    as(admin, json(post("/v1/users"), managerBody("m@test.dev", UUID.randomUUID().toString())))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Record not found"));
  }

  @Test
  void createValidationUsesPocWording() throws Exception {
    String admin = login("sa@test.dev");
    as(
            admin,
            json(
                post("/v1/users"),
                "{\"name\":\"S\",\"email\":\"x@test.dev\",\"password\":\"secret1\",\"role\":\"SUPER_ADMIN\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("SUPERADMIN cannot be created manually"));
    as(
            admin,
            json(
                post("/v1/users"),
                "{\"name\":\"S\",\"email\":\"x@test.dev\",\"password\":\"abc\",\"role\":\"ADMIN\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value("password must be longer than or equal to 6 characters"));
    as(
            admin,
            json(
                post("/v1/users"),
                "{\"name\":\"M\",\"email\":\"x@test.dev\",\"password\":\"secret1\",\"role\":\"HOSPITAL_MANAGER\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value("hospitalId must be provided if role is HOSPITAL_MANAGER"));
    as(
            admin,
            json(
                post("/v1/users"),
                "{\"name\":\"H\",\"email\":\"x@test.dev\",\"password\":\"secret1\",\"role\":\"HOSPITAL\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("Each file name must be a string"))
        .andExpect(jsonPath("$.message[1]").value("rateListFileNames must be an array"));
  }

  @Test
  void hospitalRolesCannotCreateUsers() throws Exception {
    String admin = login("sa@test.dev");
    createUser(admin, hospitalBody("h@test.dev", "City Care"));
    as(
            login("h@test.dev"),
            json(
                post("/v1/users"),
                "{\"name\":\"S\",\"email\":\"x@test.dev\",\"password\":\"secret1\",\"role\":\"ADMIN\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("Access denied: insufficient permission"));
    as(login("h@test.dev"), get("/v1/users")).andExpect(status().isForbidden());
  }

  // ---------- register

  @Test
  void registerCreatesAUserAndReturnsATokenForIt() throws Exception {
    String admin = login("sa@test.dev");
    String res =
        as(
                admin,
                json(
                    post("/v1/auth/register"),
                    "{\"email\":\"Reg@test.dev\",\"password\":\"secret1\",\"name\":\"Reg\",\"role\":\"ADMIN\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.user.email").value("reg@test.dev"))
            .andExpect(jsonPath("$.user.hospitalId").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String token = JsonPath.read(res, "$.access_token");
    as(token, get("/v1/users")).andExpect(status().isOk());
    as(
            admin,
            json(
                post("/v1/auth/register"),
                "{\"email\":\"reg@test.dev\",\"password\":\"secret1\",\"name\":\"Reg\",\"role\":\"ADMIN\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Email already in use"));
    mvc.perform(
            json(
                post("/v1/auth/register"),
                "{\"email\":\"r2@test.dev\",\"password\":\"secret1\",\"name\":\"R\",\"role\":\"ADMIN\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("No auth token"));
  }

  // ---------- list and dropdown

  @Test
  void listPagesFiltersAndSorts() throws Exception {
    String admin = login("sa@test.dev");
    createUser(admin, hospitalBody("h@test.dev", "Beta Hospital"));
    createUser(admin, hospitalBody("h2@test.dev", "Alpha Hospital"));
    createUser(
        admin,
        "{\"name\":\"Zed\",\"email\":\"z@test.dev\",\"password\":\"secret1\",\"role\":\"ADMIN\"}");
    as(
            admin,
            get("/v1/users")
                .param("role", "HOSPITAL")
                .param("sortBy", "name")
                .param("sortOrder", "asc"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(2))
        .andExpect(jsonPath("$.data[0].name").value("Alpha Hospital"))
        .andExpect(
            jsonPath("$.data[0].rateListUrls[0]").value("http://files.test/hospitals/a.pdf"));
    as(admin, get("/v1/users").param("name", "ZE")).andExpect(jsonPath("$.total").value(1));
    as(admin, get("/v1/users").param("name", "%")).andExpect(jsonPath("$.total").value(0));
    as(admin, get("/v1/users").param("take", "0"))
        .andExpect(jsonPath("$.total").value(4))
        .andExpect(jsonPath("$.data").isEmpty());
    as(admin, get("/v1/users").param("take", "51")).andExpect(status().isBadRequest());
    as(admin, get("/v1/users").param("sortBy", "nope"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value(org.hamcrest.Matchers.startsWith("sortBy must be one of")));
    as(admin, get("/v1/users").param("role", "SUPER_ADMIN"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message[0]").value("SUPERADMIN cannot be created manually"));
  }

  @Test
  void dropdownHidesSuperAdminsAndFilters() throws Exception {
    String admin = login("sa@test.dev");
    createUser(admin, hospitalBody("h@test.dev", "City Care"));
    as(admin, get("/v1/users/dropdown"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].name").value("City Care"))
        .andExpect(jsonPath("$[0].role").value("HOSPITAL"));
    as(admin, get("/v1/users/dropdown").param("search", "zzz"))
        .andExpect(jsonPath("$.length()").value(0));
    as(admin, get("/v1/users/dropdown").param("role", "NOPE"))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.message[0]")
                .value(org.hamcrest.Matchers.startsWith("role must be one of")));
  }

  // ---------- read (Q6)

  @Test
  void hospitalUsersReadOnlyThemselvesAndTheirOwnPeople() throws Exception {
    String admin = login("sa@test.dev");
    String a = createUser(admin, hospitalBody("a@test.dev", "Hospital A"));
    String b = createUser(admin, hospitalBody("b@test.dev", "Hospital B"));
    String mgrA = createUser(admin, managerBody("ma@test.dev", a));
    String tokenA = login("a@test.dev");
    as(tokenA, get("/v1/users/" + a)).andExpect(status().isOk());
    as(tokenA, get("/v1/users/" + mgrA)).andExpect(status().isOk());
    as(tokenA, get("/v1/users/" + b)).andExpect(status().isForbidden());
    String tokenM = login("ma@test.dev");
    as(tokenM, get("/v1/users/" + mgrA)).andExpect(status().isOk());
    as(tokenM, get("/v1/users/" + a)).andExpect(status().isOk());
    as(tokenM, get("/v1/users/" + b)).andExpect(status().isForbidden());
    as(admin, get("/v1/users/" + UUID.randomUUID())).andExpect(status().isNotFound());
  }

  // ---------- update

  @Test
  void updateRules() throws Exception {
    String admin = login("sa@test.dev");
    String a = createUser(admin, hospitalBody("a@test.dev", "Hospital A"));
    String b = createUser(admin, hospitalBody("b@test.dev", "Hospital B"));
    String mgrA = createUser(admin, managerBody("ma@test.dev", a));
    String tokenA = login("a@test.dev");

    // a hospital edits itself; role is silently ignored
    as(tokenA, json(patch("/v1/users/" + a), "{\"address\":\"1 New Road\",\"role\":\"ADMIN\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.address").value("1 New Road"))
        .andExpect(jsonPath("$.role").value("HOSPITAL"));
    as(tokenA, json(patch("/v1/users/" + b), "{\"name\":\"Hacked\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("You can only update your own profile"));

    // a manager cannot move to another hospital
    as(
            login("ma@test.dev"),
            json(patch("/v1/users/" + mgrA), "{\"name\":\"Renamed\",\"hospitalId\":\"" + b + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hospital.id").value(a));

    // admin changes hospital name and rate list; email and password are ignored
    as(
            admin,
            json(
                patch("/v1/users/" + b),
                "{\"hospitalName\":\"B Pvt\",\"rateListFileNames\":[\"hospitals/x.pdf\"],\"email\":\"new@test.dev\",\"password\":\"another1\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hospitalName").value("B Pvt"))
        .andExpect(jsonPath("$.rateListFileNames[0]").value("hospitals/x.pdf"))
        .andExpect(jsonPath("$.email").value("b@test.dev"));
    login("b@test.dev");

    // super admins cannot be changed; unknown ids are 404
    as(admin, json(patch("/v1/users/" + superId), "{\"name\":\"Nope\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("SUPERADMIN role can't be modified!"));
    as(admin, json(patch("/v1/users/" + UUID.randomUUID()), "{\"name\":\"X\"}"))
        .andExpect(status().isNotFound());
    // moving a login to or from HOSPITAL is refused (it would break the hospital link)
    as(admin, json(patch("/v1/users/" + mgrA), "{\"role\":\"HOSPITAL\",\"rateListFileNames\":[]}"))
        .andExpect(status().isBadRequest());
  }

  // ---------- delete

  @Test
  void deletingAHospitalRemovesItsManagersAndKeepsItsPatientsUnlinked() throws Exception {
    String admin = login("sa@test.dev");
    String a = createUser(admin, hospitalBody("a@test.dev", "Hospital A"));
    createUser(admin, managerBody("ma@test.dev", a));
    jdbc.sql("insert into hospitals.patient (id, name, age, hospital_id) values (?, 'P', 40, ?)")
        .params(UUID.randomUUID(), UUID.fromString(a))
        .update();
    com.nextloop.ospital.FakeStorageConfig.STORAGE.put(
        "hospitals/a.pdf", new byte[1], "application/pdf", java.util.Map.of());
    as(admin, delete("/v1/users/" + a))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(a))
        .andExpect(jsonPath("$.rateListFileNames[0]").value("hospitals/a.pdf"));
    assertThat(
            jdbc.sql("select count(*) from identity.app_user where role <> 'SUPER_ADMIN'")
                .query(Long.class)
                .single())
        .isZero();
    assertThat(jdbc.sql("select count(*) from hospitals.hospital").query(Long.class).single())
        .isZero();
    assertThat(jdbc.sql("select hospital_id from hospitals.patient").query(UUID.class).optional())
        .isEmpty();
    as(admin, delete("/v1/users/" + a)).andExpect(status().isNotFound());
    as(admin, delete("/v1/users/" + superId))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("SUPERADMIN role can't be modified!"));
  }
}
