# Bank-Wide Services Dockerfile
FROM ghcr.io/graalvm/graalvm-ce:ol8-java21:latest
WORKDIR /app

COPY build/libs/bankwide-services-1.0.0.jar app.jar

EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]