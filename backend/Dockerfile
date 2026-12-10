# Build stage — Gradle + JDK 21
FROM gradle:8.10-jdk21-alpine AS builder
WORKDIR /workspace

# Aliyun mirrors for reliability when Maven Central rate-limits
RUN mkdir -p /root/.gradle && cat > /root/.gradle/init.gradle <<'EOF'
allprojects {
    repositories {
        mavenLocal()
        maven { url 'https://maven.aliyun.com/repository/public' }
        maven { url 'https://maven.aliyun.com/repository/central' }
        maven { url 'https://maven.aliyun.com/repository/gradle-plugin' }
        mavenCentral()
    }
}
EOF

COPY settings.gradle.kts build.gradle.kts ./
# Cache dependencies (ignore errors on first pass)
RUN gradle dependencies --no-daemon --quiet || true
COPY src ./src
RUN gradle bootJar --no-daemon -x test

# Runtime stage — JDK 21 + Spring Boot jar
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Dfile.encoding=UTF-8 -Duser.language=ru -Duser.country=RU"
ENV SPRING_PROFILES_ACTIVE=production
COPY --from=builder /workspace/build/libs/fintech-cabinet-backend.jar app.jar
EXPOSE 4000
HEALTHCHECK --interval=30s --timeout=5s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:4000/actuator/health || exit 1
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar /app/app.jar"]
