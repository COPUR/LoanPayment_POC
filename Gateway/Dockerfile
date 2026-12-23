# Gateway Dockerfile
FROM eclipse-temurin:25.0.5.1_2-jre-alpine-3.24@sha256:69c2a26e9894016e274c880fa542956d005b3755f84db765145185e87405bd89
WORKDIR /app

# Copy the built jar
COPY build/libs/gateway-service-1.0.0.jar app.jar

# Expose the port the gateway listens on, e.g. 8080
EXPOSE 8080

RUN addgroup -S appgroup && adduser -S appuser -G appgroup && chown appuser:appgroup /app/app.jar
USER appuser

# Use java -jar to run
ENTRYPOINT ["java", "-jar", "/app/app.jar"]