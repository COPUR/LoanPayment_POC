#!/usr/bin/env bash
echo "Deploying charts..."
cd infra/k8s/helm/orangehub-umbrella
helm dependency update
helm upgrade --install orangehub-umbrella .