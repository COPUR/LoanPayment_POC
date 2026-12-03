# Gateway Dockerfile
FROM ghcr.io/graalvm/graalvm-ce:ol8-java21:latest
WORKDIR /app

# Copy the built jar
COPY build/libs/gateway-service-1.0.0.jar app.jar

# Expose the port the gateway listens on, e.g. 8080
EXPOSE 8080

# Use java -jar to run
ENTRYPOINT ["java", "-jar", "/app/app.jar"]