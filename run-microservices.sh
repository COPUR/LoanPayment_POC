#!/usr/bin/env bash

# run-microservices.sh
# Runs each microservice locally using bootRun
# executable run "chmod +x run-microservices.sh"
services=("gateway" "general-transaction-services" "bank-wide-services" \
           "loan-service" "loan-payment-service")

mkdir -p logs

for svc in "${services[@]}"; do
  echo "Starting $svc with bootRun..."
  cd "$svc" || exit
  nohup ./gradlew bootRun > "../logs/$svc.log" 2>&1 &
  cd ..
done

echo "All microservices started in background. Check the logs/ folder."