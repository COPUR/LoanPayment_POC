#!/usr/bin/env bash

# ------------------------------------------------------------------------------
# setup-dev-env.sh
#
# Automates local environment setup for OrangeHubPOC microservices on macOS:
# 1. Checks prerequisites
# 2. Starts Docker Compose (Kafka, DBs, etc.)
# 3. Builds all microservices via Gradle
# -----------------Mark it executable:chmod +x setup-dev-env.sh------------------------------------------------------

check_prerequisites() {
  echo "Checking..."

echo "Checking... Docker ..."
  if ! command -v docker &>/dev/null; then
    echo "ERROR: Docker not found. Please install Docker Desktop."
    exit 1
  fi
echo "Checking... Docker checked"
echo "Checking... Docker-Compose ..."
  # Docker Compose check
  if ! command -v docker-compose &>/dev/null; then
    echo "ERROR: Docker Compose not found."
    exit 1
  fi
echo "Checking... docker-compose checked"
echo "Checking... Java ..."
  # Java check
  if ! command -v java &>/dev/null; then
    echo "ERROR: Java not found. Please install Java 21+."
    exit 1
  fi
echo "Checking... Java checked"
  echo "All prerequisites present."
}

start_docker_compose() {
  echo "Starting Docker Compose environment..."
  docker-compose up -d
  echo "Check docker-compose ps for container status."
}

build_all_services() {
  echo "Building all services with Gradle..."
  # Example: loop through subfolders or do a root multi-project build
  for service in gateway general-transaction-services bankwide-services \
                 loan-service loan-payment-service
  do
    echo "Building $service ..."
    cd "$service" || exit
    ./gradlew clean build -x test
    cd ..
  done
  echo "Build complete."
}

# MAIN
case "$1" in
  start)
    check_prereqs
    start_docker_compose
    build_all_services
    ;;
  stop)
    docker-compose down
    ;;
  *)
    echo "Usage: ./setup-dev-env.sh [start|stop]"
    ;;
esac