FROM ghcr.io/graalvm/graalvm-ce:ol8-java21:latest
WORKDIR /app

COPY build/libs/loan-service-1.0.0.jar app.jar

EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]