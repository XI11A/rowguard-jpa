FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
LABEL org.opencontainers.image.source="https://github.com/xi11a/rowguard-jpa"
LABEL org.opencontainers.image.description="Read-only PostgreSQL, MySQL, and MariaDB row scanner against JPA/Hibernate entity mappings"
LABEL org.opencontainers.image.licenses="Apache-2.0"

RUN addgroup -S rowguard && adduser -S -G rowguard rowguard
WORKDIR /app
COPY --from=build /src/rowguard-cli/target/rowguard-cli-*-all.jar /app/rowguard-cli.jar
USER rowguard

ENTRYPOINT ["java", "-jar", "/app/rowguard-cli.jar"]
CMD ["--help"]
