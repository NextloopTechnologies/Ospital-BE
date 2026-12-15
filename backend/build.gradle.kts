plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spotless)
    alias(libs.plugins.jib)
}

group = "com.nextloop.ospital"
version = "0.1.0-SNAPSHOT"

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

repositories { mavenCentral() }

dependencies {
    implementation("org.springframework.security:spring-security-oauth2-jose")
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation(platform(libs.modulith.bom))
    implementation(platform(libs.aws.bom))

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    implementation("org.springframework.modulith:spring-modulith-starter-core")
    implementation(libs.springdoc.webmvc.ui)
    implementation("software.amazon.awssdk:s3")
    implementation(libs.webp.imageio)
    implementation(libs.mapstruct)
    annotationProcessor(libs.mapstruct.processor)

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.springframework.modulith:spring-modulith-starter-test")
    testImplementation(libs.archunit)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
    useJUnitPlatform()
    // tests never read a developer's backend/.env
    systemProperty("HMS_ENV_FILE", "./no-env-file-in-tests")
}

tasks.withType<JavaCompile> {
    options.compilerArgs.add("-parameters")
    options.encoding = "UTF-8"
}

spotless {
    java {
        target("src/**/*.java")
        googleJavaFormat(libs.versions.google.java.format.get())
    }
}

jib {
    from { image = "eclipse-temurin:25-jre" }
    to { image = "ospital-api:${project.version}" }
    container {
        ports = listOf("8000")
        jvmFlags = listOf("-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "--enable-native-access=ALL-UNNAMED")
    }
}

// `./gradlew bootRun` starts the local Postgres from compose.yaml first.
// Skip with `./gradlew bootRun -PskipDb` (own database, or no Docker).
val dbUp = tasks.register<Exec>("dbUp") {
    group = "application"
    description = "Starts the local Postgres container (docker compose up -d --wait)"
    commandLine("docker", "compose", "up", "-d", "--wait")
    isIgnoreExitValue = true
    onlyIf { !project.hasProperty("skipDb") }
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    dependsOn(dbUp)
    // local runs use the "local" profile (test-user seeder); SPRING_PROFILES_ACTIVE overrides it
    systemProperty("spring.profiles.active", providers.environmentVariable("SPRING_PROFILES_ACTIVE").orElse("local").get())
}
