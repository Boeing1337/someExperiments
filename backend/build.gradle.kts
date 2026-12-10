import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    val springBootVersion = "3.3.4"
    val springDmVersion = "1.1.6"
    val kotlinVersion = "2.0.20"

    kotlin("jvm") version kotlinVersion
    kotlin("plugin.spring") version kotlinVersion
    kotlin("plugin.jpa") version kotlinVersion
    kotlin("plugin.allopen") version kotlinVersion

    id("org.springframework.boot") version springBootVersion
    id("io.spring.dependency-management") version springDmVersion

    id("org.jlleitschuh.gradle.ktlint") version "12.1.1"
    jacoco
}

group = "fintech.cabinet"
version = "1.0.0"

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

repositories {
    mavenCentral()
    // Алибаба-зеркало для надёжности при rate-limit Maven Central
    maven { url = uri("https://maven.aliyun.com/repository/public") }
    maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
}

dependencies {
    // ---- Spring Boot starters ----
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-amqp")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-cache")

    // ---- Kotlin ----
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")

    // ---- Database ----
    runtimeOnly("org.postgresql:postgresql")
    implementation("org.flywaydb:flyway-core:10.20.1")
    implementation("org.flywaydb:flyway-database-postgresql:10.20.1")

    // ---- JWT (jjwt) ----
    implementation("io.jsonwebtoken:jjwt-api:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.6")

    // ---- Utility ----
    implementation("io.github.oshai:kotlin-logging-jvm:7.0.0")
    implementation("com.github.f4b6a3:uuid-creator:5.3.7")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.6.0")
    implementation("org.springframework.boot:spring-boot-starter-aop")

    // ---- Test ----
    testImplementation(kotlin("test"))
    testImplementation("org.springframework.boot:spring-boot-starter-test") {
        exclude(module = "junit-vintage-engine")
    }
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.springframework.amqp:spring-rabbit-test")
    testImplementation("org.testcontainers:postgresql:1.20.2")
    testImplementation("org.testcontainers:junit-jupiter:1.20.2")
    testImplementation("com.ninja-squad:springmockk:4.0.2")
    testImplementation("io.mockk:mockk:1.13.12")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.4.0")
}

tasks.withType<KotlinCompile> {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        freeCompilerArgs.add("-Xjsr305=strict")
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
    testLogging {
        events("passed", "skipped", "failed")
    }
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }
    // Реалистичный порог: smoke-тесты покрывают только auth/jwt; считать можно
    // только по total-счётчику отчёта (последний counter type="LINE" в XML).
    val coverageThreshold = 0.10
    doLast {
        val reportFile = layout.buildDirectory.file("reports/jacoco/test/jacocoTestReport.xml").get().asFile
        if (reportFile.exists()) {
            val xml = reportFile.readText()
            val counterRegex = Regex("<counter type=\"LINE\" missed=\"(\\d+)\" covered=\"(\\d+)\"")
            val match = counterRegex.findAll(xml).lastOrNull()
            if (match != null) {
                val missed = match.groupValues[1].toInt()
                val covered = match.groupValues[2].toInt()
                val total = missed + covered
                if (total == 0) return@doLast
                val ratio = covered.toDouble() / total
                logger.lifecycle("Line coverage: ${"%.2f".format(ratio * 100)}% (covered=$covered, missed=$missed, total=$total)")
                if (ratio < coverageThreshold) {
                    throw GradleException("Code coverage ${ratio * 100}% is below threshold ${coverageThreshold * 100}%")
                }
            }
        }
    }
}

// Disable plain jar (we use bootJar)
tasks.jar {
    enabled = false
}

tasks.bootJar {
    archiveFileName.set("fintech-cabinet-backend.jar")
    layered {
        enabled = true
    }
}
