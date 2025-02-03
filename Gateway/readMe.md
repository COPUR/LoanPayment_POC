1.	We define a GlobalFilter (via a @Bean) that runs for each request.authzLoggingFilter
      2.	If path starts with /oidc/, we skip token checks (that’s our “login endpoint”).
      3.	GW parse the Authorization: Bearer <jwt> header. If missing or invalid → 401.
      4.	GW validate the token with JwtTokenService.
      5.	GW will do minimal checks for roles. (You could add a real resource-based check here, or rely on subprojects or some other approach.)
      6.	GW will send a message to Kafka with the user info, roles, and path.
      7.	If all is good,  let the request continue. If not, we respond with 401.
      8. We use a custom JwtTokenService to create a token with a 7-day expiration. (This is a POC; in a real system, you’d use a real OIDC provider.)
      9. Create JWT curl -X POST "http://localhost:8080/oidc/login?sub=userA&roles=admin"
      10. curl -H "Authorization: Bearer <jwt>" http://localhost:8080/loan/123
       11. Audit Log kafka-console-consumer --bootstrap-server localhost:9092 --topic gateway-audit
      12. 
In a more advanced scenario, we might do a 403 if the user is authenticated but not authorized. But for this POC, we’re returning 401 for any invalid token scenario.

1.	User calls Gateway endpoint (POST /oidc/login) with a sub (user ID) and roles. We simulate an “OIDC credentials” scenario. The JwtTokenService either returns an existing token if unexpired or creates a new 7-day token.
2.	For business calls (like GET /loan/123), the gateway GlobalFilter checks the Authorization: Bearer ... header → validates token → logs to Kafka → routes the request to the back-end microservice (loan-service).
3.	If token is invalid or missing, respond with 401. If valid, pass it on.
4.	Kafka receives the gateway log messages, which can be consumed by Logstash → ELK.

This meets the scenario:
1.	A user with OIDC credentials effectively obtains a 7-day token.
2.	The gateway checks authentication & authorization on each request.
3.	On success, the gateway logs to Kafka for ELK ingestion.

Usage

1. Acquire a Token

Send a POST request to the “OIDC-like” login endpoint:
curl -X POST "http://localhost:8080/oidc/login?sub=user123&roles=admin&roles=customer"
sub = user ID / subject
•	roles = list of roles

The response is a JWT token valid for 7 days. If user123 already has a valid token, it reuses that token.

2. Access a Microservice Endpoint

Example: Access Loan Service route.
curl -H "Authorization: Bearer <jwt_token>" \http://localhost:8080/loan/123
The gateway’s global filter will:
1.	Validate the JWT signature & expiration.
2.	Check roles if needed.
3.	Log the request to Kafka.
4.	Route the request to http://localhost:8081/loan/123.

If the token is invalid or missing, you receive 401 Unauthorized.

3. Check the Audit Log
   Kafka Logging
   •	The gateway publishes a log message to the gateway-audit topic whenever a valid request passes.
   •	If needed, use kafka-console-consumer to see logs:
kafka-console-consumer --bootstrap-server localhost:9092 \
   --topic gateway-audit --from-beginning
   Expectation to see messages like Authenticated user=user123 roles=[admin, customer] path=/loan/123.

Extending & Customizing
1.	Additional Routes: Modify application.yml or define a RouteLocator bean to forward /someService/** to a new microservice.
2.	Role-based Resource checks: Add logic in the global filter or a database lookup if you want advanced authorization for each endpoint.
3.	Token Storage: For a real environment, store tokens or user sessions in Redis or a database, rather than an in-memory approach.
4.	Production secrets: Avoid hardcoding secrets in code; use environment variables or Vault.
      For production, secure the /oidc/login endpoint with TLS/HTTPS, store secrets securely, etc.