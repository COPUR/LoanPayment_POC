FROM ghcr.io/graalvm/graalvm-ce:ol8-java21:latest
WORKDIR /app

COPY build/libs/general-transaction-service-1.0.0.jar app.jar

EXPOSE 8090
ENTRYPOINT ["java", "-jar", "/app/app.jar"]