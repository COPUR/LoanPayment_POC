op-Level Directory
•	gateway/: Spring Boot app as API Gateway (using Redis, MongoDB, and optional RBC/kill-switch logic). \n
•	general-transaction-services/: Kafka producers/consumers, uses MongoDB for event logs, etc. \n 
•	bankwide-services/: Contains common functionalities like auth (JWT issuance, user management) or universal reference data, using MongoDB. \n
•	loan-service/: Core loan management, uses PostgreSQL + MongoDB for event storage. \n
•	loan-payment-service/: Payment scheduling, uses PostgreSQL + MongoDB for concurrency events. \n
•	
•	.gitpod.yml / .gitpod.Dockerfile: GitPod environment config (installs Docker, k3d, etc.).  \n
•	docker-compose.yml: Optional local environment for Kafka, Zookeeper, Nexus, ELK, databases, etc. \b
•	infra/: \n
•	cloud-infra/: Terraform scripts for provisioning cloud resources. \n
•	k8s/: Kubernetes manifests (Deployments, Services, Ingress, etc.) for each microservice.