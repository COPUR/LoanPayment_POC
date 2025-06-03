# Pod Restart Troubleshooting - Verbose Logging & Action Plan

## 🔍 **VERBOSE LOGGING STRATEGY**

### **1. Kubernetes Events & Pod Lifecycle**

```bash
# Check why pods are being killed
kubectl describe pod <pod-name> | grep -A 10 "Events:"

# Get recent events for the namespace
kubectl get events --sort-by='.lastTimestamp' | grep <pod-name>

# Check pod restart history
kubectl get pods <pod-name> -o yaml | grep -A 5 "restartCount"

# Detailed pod status
kubectl describe pod <pod-name> | grep -E "Status:|Reason:|Exit Code:|Started:|Finished:"
```

### **2. Application Logs with Enhanced Verbosity**

```yaml
# PRODUCTION-SAFE logging - MINIMAL impact
logging:
  level:
    root: WARN                          # Reduce noise
    org.springframework.boot.actuate.health.MongoHealthIndicator: INFO  # Only INFO, not DEBUG
    org.mongodb.driver.cluster: INFO    # Connection state changes only
    org.mongodb.driver.connection: WARN # Only failures/errors
    com.yourapp: INFO                   # Your app logs stay same
  pattern:
    console: "%d{HH:mm:ss.SSS} %-5level %logger{36} - %msg%n"  # Shorter format
```

**⚠️ ROLLBACK PLAN**: Keep original logging config ready
```yaml
# Save this as rollback-logging.yaml
logging:
  level:
    root: INFO  # Your original setting
```

### **3. PRODUCTION-SAFE Health Check Monitoring**

```bash
# NON-INTRUSIVE monitoring (runs outside pod)
# Check every 5 minutes, not every 30 seconds
while true; do
  echo "$(date): Pod Status Check"
  kubectl get pod <pod-name> -o custom-columns="STATUS:.status.phase,RESTARTS:.status.containerStatuses[0].restartCount,READY:.status.containerStatuses[0].ready"
  kubectl top pod <pod-name> --containers 2>/dev/null || echo "Metrics unavailable"
  sleep 300  # 5 minutes, not aggressive
done

# ONLY if health checks are suspected - run sparingly
kubectl exec <pod-name> -- curl -s -m 5 http://localhost:8080/actuator/health/liveness | jq '.status'
```

### **4. PRODUCTION-SAFE Resource Usage Monitoring**

```bash
# Use existing monitoring tools first
# Check your existing APM/monitoring dashboard

# Lightweight external monitoring
kubectl top pod <pod-name> --containers > resource-usage.log
sleep 300 && kubectl top pod <pod-name> --containers >> resource-usage.log

# Memory/CPU trends (non-intrusive)
watch -n 300 'kubectl top pod <pod-name> --containers' | tee resource-trends.log

# AVOID running these in production:
# - kubectl exec commands that consume resources
# - Continuous curl commands to health endpoints
# - Any commands that generate additional load
```

---

## 📋 **COMPREHENSIVE TROUBLESHOOTING CHECKLIST**

### **🔴 CRITICAL - Check These First (5 minutes)**

**Pod Status & Events**:
- [ ] `kubectl describe pod <pod-name> | grep -A 10 "Events:"`
- [ ] `kubectl get events --sort-by='.lastTimestamp' | grep <pod-name> | tail -10`
- [ ] Check exit code: `kubectl describe pod <pod-name> | grep "Exit Code"`
- [ ] Check restart count: `kubectl get pod <pod-name> -o yaml | grep restartCount`

**Resource Issues**:
- [ ] Check for OOMKilled: `kubectl describe pod <pod-name> | grep -i "OOMKilled"`
- [ ] Resource usage: `kubectl top pod <pod-name> --containers`
- [ ] Resource limits: `kubectl describe pod <pod-name> | grep -A 5 "Limits:"`

---

### **🟡 INVESTIGATION - Deeper Analysis (15 minutes)**

**Health Checks**:
- [ ] Review probe configuration: `kubectl get pod <pod-name> -o yaml | grep -A 10 "Probe"`
- [ ] Test health endpoints: `kubectl exec <pod-name> -- curl -I http://localhost:8080/actuator/health/liveness`
- [ ] Check health endpoint response time: `kubectl exec <pod-name> -- time curl -s http://localhost:8080/actuator/health`

**Application Logs**:
- [ ] Recent errors: `kubectl logs <pod-name> --since=24h | grep -E "ERROR|FATAL|Exception" | tail -20`
- [ ] MongoDB issues: `kubectl logs <pod-name> | grep -E "mongo|connection|timeout" | tail -20`
- [ ] Startup timing: `kubectl logs <pod-name> | grep "Started.*Application.*in.*seconds"`
- [ ] Previous restart context: `kubectl logs <pod-name> --previous | tail -50`

**Network & Connectivity**:
- [ ] DNS resolution: `kubectl exec <pod-name> -- nslookup mongo-host1.company.com`
- [ ] Network connectivity: `kubectl exec <pod-name> -- nc -zv mongo-host1.company.com 27017`
- [ ] Service endpoints: `kubectl get endpoints | grep mongo`

---

### **🟢 RESOLUTION - Fix Common Issues (30+ minutes)**

**Health Check Tuning**:
- [ ] Increase `initialDelaySeconds` if startup is slow
- [ ] Increase `timeoutSeconds` if responses are slow
- [ ] Increase `failureThreshold` to reduce sensitivity
- [ ] Add `startupProbe` for long initialization times

**Resource Optimization**:
- [ ] Increase memory limits if seeing OOMKilled
- [ ] Tune JVM heap settings with `JAVA_OPTS`
- [ ] Add resource requests to guarantee allocation
- [ ] Monitor resource usage over time

**MongoDB Connection Tuning**:
- [ ] Optimize connection pool settings in MongoDB URI
- [ ] Increase connection timeouts
- [ ] Add retry logic and circuit breakers
- [ ] Monitor connection pool metrics

**Application Configuration**:
- [ ] Enable lazy initialization for faster startup
- [ ] Configure appropriate logging levels
- [ ] Optimize database initialization
- [ ] Add graceful shutdown handling

---

### **🔧 PRODUCTION SAFETY CHECKLIST**

**Before Making Changes**:
- [ ] **Backup current configuration** (deployment.yaml, application.yaml)
- [ ] **Test in staging** if available
- [ ] **Schedule maintenance window** for changes
- [ ] **Notify team** of planned changes
- [ ] **Prepare rollback plan**

**Change Process**:
- [ ] **Validate configuration** with `kubectl apply --dry-run=client`
- [ ] **Apply minimal changes** first (logging, monitoring)
- [ ] **Monitor immediately** after changes
- [ ] **Document changes** and results
- [ ] **Verify functionality** end-to-end

**Rollback Triggers**:
- [ ] **Any new errors** in application logs
- [ ] **Performance degradation** (>200ms response time increase)
- [ ] **Increased restart frequency**
- [ ] **User-reported issues**
- [ ] **Log volume spike** (>50% increase)

---

### **📊 MONITORING & ALERTING SETUP**

**Essential Monitoring**:
- [ ] **Pod restart count** - Alert if >1 restart in 6 hours
- [ ] **Memory usage** - Alert if >80% of limit
- [ ] **Health check failures** - Alert if >3 consecutive failures
- [ ] **Application startup time** - Alert if >2 minutes
- [ ] **MongoDB connection errors** - Alert if any connection failures

**Log Monitoring**:
- [ ] **ERROR/FATAL level** logs - Alert immediately
- [ ] **Health check timeouts** - Alert if pattern detected
- [ ] **OOMKilled events** - Alert immediately
- [ ] **Connection timeout patterns** - Alert if >5 in hour

**Automated Responses**:
- [ ] **Auto-restart** for known transient issues
- [ ] **Auto-scale** resources based on usage
- [ ] **Auto-remediation** for common problems
- [ ] **Alert routing** to on-call team

---

### **📝 INCIDENT RESPONSE PLAYBOOK**

**Immediate Response (0-15 minutes)**:
1. [ ] **Acknowledge alert** and assess impact
2. [ ] **Check pod status** and recent events
3. [ ] **Review recent changes** (deployments, config)
4. [ ] **Check external dependencies** (MongoDB, networks)
5. [ ] **Escalate if critical** and unable to resolve quickly

**Investigation Phase (15-60 minutes)**:
1. [ ] **Gather logs** from current and previous restarts
2. [ ] **Analyze patterns** in restart timing and causes
3. [ ] **Test connectivity** to external services
4. [ ] **Review resource usage** trends
5. [ ] **Identify root cause** using use case guides above

**Resolution Phase (1+ hours)**:
1. [ ] **Apply appropriate fix** based on root cause
2. [ ] **Monitor for improvement** over 2-3 restart cycles
3. [ ] **Document solution** for future reference
4. [ ] **Update monitoring** if new patterns discovered
5. [ ] **Conduct post-incident review**

---

## 🎯 **ACTION PLAN BY USE CASE**

### **🔍 DIAGNOSTIC FLOW - Determine Root Cause**

**Step 1: Quick Classification**
```bash
# Run this first to classify the problem
kubectl describe pod <pod-name> | grep -A 5 "Last State:"
kubectl get events --sort-by='.lastTimestamp' | grep <pod-name> | tail -5
```

**Step 2: Check Common Indicators**
- [ ] **Exit Code 0** = Graceful shutdown (likely health check or external signal)
- [ ] **Exit Code 1** = Application error
- [ ] **Exit Code 137** = SIGKILL (OOMKilled or resource limits)
- [ ] **Exit Code 143** = SIGTERM (graceful termination)
- [ ] **OOMKilled** = Memory limits exceeded
- [ ] **Evicted** = Node resource pressure
- [ ] **ImagePullBackOff** = Registry/image issues

---

### **Use Case 1: Health Check Failures (Most Likely)**

**Symptoms**: Pod restarts every day, MongoDB connection errors during startup

**Investigation Checklist**:
- [ ] Check current health check timeouts
- [ ] Test health endpoints manually  
- [ ] Monitor health check response times
- [ ] Check for MongoDB connectivity during health checks
- [ ] Review application startup time vs probe timing

**Commands**:
```bash
# Check current health check configuration
kubectl get pod <pod-name> -o yaml | grep -A 10 "livenessProbe"
kubectl get pod <pod-name> -o yaml | grep -A 10 "readinessProbe"

# Test health endpoints manually
kubectl exec <pod-name> -- curl -I http://localhost:8080/actuator/health/liveness
kubectl exec <pod-name> -- curl -I http://localhost:8080/actuator/health/readiness

# Check health endpoint response time
kubectl exec <pod-name> -- time curl -s http://localhost:8080/actuator/health
```

**Resolution Checklist**:
- [ ] Increase initialDelaySeconds to allow proper startup
- [ ] Increase timeoutSeconds for slow responses
- [ ] Increase failureThreshold to reduce sensitivity
- [ ] Adjust periodSeconds to reduce probe frequency
- [ ] Add separate startup probe if using Kubernetes 1.16+

```yaml
# Adjust health check timeouts in deployment.yaml
livenessProbe:
  httpGet:
    path: /actuator/health/liveness
    port: 8080
  initialDelaySeconds: 120    # Increase from default
  periodSeconds: 30           # Check every 30s
  timeoutSeconds: 10          # Increase timeout
  failureThreshold: 5         # Allow more failures
  
readinessProbe:
  httpGet:
    path: /actuator/health/readiness
    port: 8080
  initialDelaySeconds: 60     # Increase startup time
  periodSeconds: 15
  timeoutSeconds: 10
  failureThreshold: 3

# Add startup probe (Kubernetes 1.16+)
startupProbe:
  httpGet:
    path: /actuator/health
    port: 8080
  initialDelaySeconds: 30
  periodSeconds: 10
  timeoutSeconds: 5
  failureThreshold: 30        # 5 minutes max startup time
```

---

### **Use Case 2: Memory/Resource Limits**

**Symptoms**: OOMKilled, high memory usage, slow MongoDB connections

**Investigation Checklist**:
- [ ] Check for OOMKilled events
- [ ] Monitor memory usage trends
- [ ] Review JVM heap configuration
- [ ] Check for memory leaks
- [ ] Analyze garbage collection patterns

**Commands**:
```bash
# Check resource limits
kubectl describe pod <pod-name> | grep -A 5 "Limits:"
kubectl describe pod <pod-name> | grep -A 5 "Requests:"

# Check for OOMKilled
kubectl describe pod <pod-name> | grep -i "OOMKilled"
kubectl get events | grep -i "OOM"

# Memory usage analysis
kubectl top pod <pod-name> --containers
kubectl exec <pod-name> -- cat /proc/meminfo
kubectl exec <pod-name> -- jstat -gc $(kubectl exec <pod-name> -- jps | grep -v Jps | awk '{print $1}')

# Check memory usage trends
kubectl exec <pod-name> -- cat /sys/fs/cgroup/memory/memory.usage_in_bytes
```

**Resolution Checklist**:
- [ ] Increase memory limits and requests
- [ ] Tune JVM heap settings
- [ ] Implement memory monitoring
- [ ] Add memory leak detection
- [ ] Configure swap accounting if needed

```yaml
# Increase resource limits in deployment.yaml
resources:
  limits:
    memory: "2Gi"      # Increase from current
    cpu: "1000m"
  requests:
    memory: "1Gi"      # Increase requests
    cpu: "500m"

# Add JVM tuning
env:
- name: JAVA_OPTS
  value: "-Xmx1536m -Xms1024m -XX:+UseG1GC -XX:MaxGCPauseMillis=200 -XX:+PrintGCDetails"
- name: JVM_ARGS
  value: "-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/tmp"
```

---

### **Use Case 3: MongoDB Connection Pool Issues**

**Symptoms**: Connection timeouts, pool exhaustion, slow responses

**Investigation Checklist**:
- [ ] Check MongoDB connection pool metrics
- [ ] Monitor connection pool size vs usage
- [ ] Review connection timeout settings
- [ ] Check for connection leaks
- [ ] Monitor MongoDB server load

**Commands**:
```bash
# Check MongoDB connection pool metrics
kubectl exec <pod-name> -- curl http://localhost:8080/actuator/metrics/mongodb.driver.pool.size
kubectl exec <pod-name> -- curl http://localhost:8080/actuator/metrics/mongodb.driver.pool.checkedout

# MongoDB driver logs
kubectl logs <pod-name> | grep -E "mongodb|pool|connection" | tail -100

# Check connection timeouts in logs
kubectl logs <pod-name> | grep -E "timeout|SocketException|connection.*failed"

# Monitor connection patterns
kubectl logs <pod-name> --since=1h | grep -c "connection"
```

**Resolution Checklist**:
- [ ] Tune connection pool parameters
- [ ] Increase connection timeouts
- [ ] Fix connection leaks if found
- [ ] Add connection retry logic
- [ ] Monitor pool usage over time

```yaml
# Add MongoDB connection tuning
spring:
  data:
    mongodb:
      uri: "mongodb://mongo-user:PASSWORD@mongo-host1.company.com:27017,mongo-host2.company.com:27017,mongo-host3.company.com:27017,mongo-host4.company.com:27017/your-database?replicaSet=your-replica-set&maxPoolSize=50&minPoolSize=5&maxIdleTimeMS=300000&connectTimeoutMS=20000&socketTimeoutMS=20000&serverSelectionTimeoutMS=30000&retryWrites=true&retryReads=true"
```

---

### **Use Case 4: Application Startup Issues**

**Symptoms**: Long startup times, initialization failures, dependency timeouts

**Investigation Checklist**:
- [ ] Measure actual startup time
- [ ] Check dependency initialization order
- [ ] Monitor resource usage during startup
- [ ] Review lazy loading configuration
- [ ] Check for blocking initialization

**Commands**:
```bash
# Startup timing analysis
kubectl logs <pod-name> | grep -E "Started|Completed|Failed" | head -50

# Check application startup sequence
kubectl logs <pod-name> | grep -E "ApplicationContext|MongoClient|DataSource"

# Check startup time
kubectl logs <pod-name> | grep "Started.*Application.*in.*seconds"

# Monitor startup resource usage
kubectl top pod <pod-name> --containers
```

**Resolution Checklist**:
- [ ] Enable lazy initialization
- [ ] Optimize database connections
- [ ] Defer non-critical initialization
- [ ] Add startup progress logging
- [ ] Configure appropriate startup probes

```yaml
# Optimize startup configuration
spring:
  main:
    lazy-initialization: true
  jpa:
    defer-datasource-initialization: false
  data:
    mongodb:
      auto-index-creation: false  # Disable if not needed
      
management:
  health:
    mongo:
      enabled: true
    readiness-state:
      enabled: true
    liveness-state:
      enabled: true

# Add startup optimization
server:
  tomcat:
    threads:
      max: 50
      min-spare: 10
```

---

### **Use Case 5: Network/DNS Resolution Issues**

**Symptoms**: DNS lookup failures, connection timeouts, intermittent connectivity

**Investigation Checklist**:
- [ ] Check DNS resolution from pod
- [ ] Verify service discovery
- [ ] Test network connectivity to external services
- [ ] Check NetworkPolicy restrictions
- [ ] Verify service mesh configuration

**Commands**:
```bash
# DNS resolution test
kubectl exec <pod-name> -- nslookup mongo-host1.company.com
kubectl exec <pod-name> -- dig mongo-host1.company.com

# Network connectivity test
kubectl exec <pod-name> -- nc -zv mongo-host1.company.com 27017
kubectl exec <pod-name> -- telnet mongo-host1.company.com 27017

# Check DNS configuration
kubectl exec <pod-name> -- cat /etc/resolv.conf
kubectl get svc kube-dns -n kube-system
```

**Resolution Checklist**:
- [ ] Add explicit DNS servers if needed
- [ ] Update NetworkPolicy to allow required traffic
- [ ] Configure service mesh properly
- [ ] Add hostname aliases in pod spec
- [ ] Implement retry logic with exponential backoff

```yaml
# DNS configuration fix
spec:
  dnsPolicy: ClusterFirst
  dnsConfig:
    options:
    - name: ndots
      value: "2"
    - name: edns0
```

---

### **Use Case 6: Configuration Drift/Secret Updates**

**Symptoms**: Authentication failures, missing environment variables, config mismatch

**Investigation Checklist**:
- [ ] Compare current config with expected
- [ ] Check secret/configmap versions
- [ ] Verify environment variable injection
- [ ] Check volume mounts
- [ ] Review recent configuration changes

**Commands**:
```bash
# Check current configuration
kubectl get pod <pod-name> -o yaml | grep -A 10 "env:"
kubectl describe pod <pod-name> | grep -A 5 "Mounts:"

# Check secrets and configmaps
kubectl get secrets | grep mongo
kubectl get configmaps | grep app-config
kubectl describe secret <secret-name>

# Compare configurations
kubectl diff -f deployment.yaml
```

**Resolution Checklist**:
- [ ] Update secrets/configmaps to correct values
- [ ] Restart deployment to pick up new config
- [ ] Implement configuration validation
- [ ] Add config change notifications
- [ ] Use immutable configurations where possible

---

### **Use Case 7: Scheduled Jobs/Cron Conflicts**

**Symptoms**: Restarts at exact same time daily, external process interference

**Investigation Checklist**:
- [ ] Check for scheduled maintenance windows
- [ ] Review backup job schedules
- [ ] Check node maintenance/patching schedules
- [ ] Look for cluster autoscaling events
- [ ] Review log rotation or cleanup jobs

**Commands**:
```bash
# Check restart timing patterns
kubectl logs <pod-name> --since=168h | grep "Started.*Application" | awk '{print $1" "$2}'

# Check cronjobs in cluster
kubectl get cronjobs --all-namespaces
kubectl get jobs --all-namespaces | grep $(date +%m-%d)

# Check node events
kubectl get events --all-namespaces | grep $(kubectl get pod <pod-name> -o jsonpath='{.spec.nodeName}')
```

**Resolution Checklist**:
- [ ] Coordinate with ops team on maintenance schedules
- [ ] Adjust pod disruption budgets
- [ ] Implement graceful shutdown handling
- [ ] Move critical workloads to different time windows
- [ ] Add pod anti-affinity rules

---

### **Use Case 8: Security/Certificate Issues**

**Symptoms**: TLS handshake failures, certificate expired errors, authentication timeouts

**Investigation Checklist**:
- [ ] Check certificate expiration dates
- [ ] Verify CA certificate chain
- [ ] Test TLS connectivity
- [ ] Check certificate rotation
- [ ] Review security policies

**Commands**:
```bash
# Check certificates
kubectl exec <pod-name> -- openssl s_client -connect mongo-host1.company.com:27017 -servername mongo-host1.company.com

# Check mounted certificates
kubectl exec <pod-name> -- ls -la /etc/ssl/certs/
kubectl exec <pod-name> -- openssl x509 -in /path/to/cert.pem -text -noout

# Check certificate expiration
kubectl get secrets -o jsonpath='{range .items[*]}{.metadata.name}{"\t"}{.data.tls\.crt}{"\n"}{end}' | while read name cert; do echo -n "$name: "; echo $cert | base64 -d | openssl x509 -noout -enddate; done
```

**Resolution Checklist**:
- [ ] Renew expired certificates
- [ ] Update certificate rotation process
- [ ] Add certificate monitoring alerts
- [ ] Implement automatic certificate renewal
- [ ] Update trust stores and CA bundles

---

### **Use Case 9: Storage/Volume Issues**

**Symptoms**: Disk full errors, volume mount failures, I/O errors

**Investigation Checklist**:
- [ ] Check disk usage on pod
- [ ] Verify persistent volume claims
- [ ] Check volume mount permissions
- [ ] Review storage class configuration
- [ ] Monitor I/O performance

**Commands**:
```bash
# Check disk usage
kubectl exec <pod-name> -- df -h
kubectl exec <pod-name> -- du -sh /tmp /var/log

# Check volume mounts
kubectl describe pod <pod-name> | grep -A 10 "Mounts:"
kubectl get pvc
kubectl describe pv <pv-name>

# Check storage class
kubectl get storageclass
kubectl describe storageclass <storage-class-name>
```

**Resolution Checklist**:
- [ ] Clean up unnecessary files
- [ ] Increase volume size if possible
- [ ] Implement log rotation
- [ ] Add disk space monitoring
- [ ] Configure appropriate storage class

```yaml
# Add volume size and cleanup
spec:
  containers:
  - name: app
    volumeMounts:
    - name: tmp-cleanup
      mountPath: /tmp
    env:
    - name: LOGGING_FILE_MAX_SIZE
      value: "100MB"
    - name: LOGGING_FILE_MAX_HISTORY
      value: "3"
```

---

### **Use Case 10: JVM/Garbage Collection Issues**

**Symptoms**: Long GC pauses, OutOfMemoryError, high CPU during GC

**Investigation Checklist**:
- [ ] Check GC logs and metrics
- [ ] Monitor heap usage patterns
- [ ] Review JVM tuning parameters
- [ ] Check for memory leaks
- [ ] Analyze thread dumps

**Commands**:
```bash
# Check JVM process
kubectl exec <pod-name> -- jps -v
kubectl exec <pod-name> -- jstat -gc $(kubectl exec <pod-name> -- jps | grep -v Jps | awk '{print $1}') 5s

# Check memory usage
kubectl exec <pod-name> -- jcmd $(kubectl exec <pod-name> -- jps | grep -v Jps | awk '{print $1}') GC.run_finalization
kubectl exec <pod-name> -- cat /proc/meminfo

# GC analysis (if enabled)
kubectl logs <pod-name> | grep -E "GC|heap|OutOfMemory"
```

**Resolution Checklist**:
- [ ] Tune JVM heap sizes
- [ ] Adjust GC algorithm
- [ ] Enable GC logging
- [ ] Fix memory leaks if identified
- [ ] Increase resource limits

```yaml
# JVM tuning
env:
- name: JAVA_OPTS
  value: "-Xmx1536m -Xms1024m -XX:+UseG1GC -XX:MaxGCPauseMillis=200 -XX:+PrintGC -XX:+PrintGCDetails"
- name: JVM_ARGS
  value: "-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/tmp"
```

---

### **Use Case 11: External Dependencies Failures**

**Symptoms**: Timeout errors, service unavailable, dependency cascade failures

**Investigation Checklist**:
- [ ] Check external service health
- [ ] Verify API endpoints availability
- [ ] Test network connectivity
- [ ] Review dependency timeouts
- [ ] Check circuit breaker status

**Commands**:
```bash
# Test external dependencies
kubectl exec <pod-name> -- curl -I https://external-api.company.com/health
kubectl exec <pod-name> -- nc -zv external-service.com 443

# Check service endpoints
kubectl get endpoints
kubectl describe service <service-name>

# Check ingress/load balancer
kubectl get ingress
kubectl describe ingress <ingress-name>
```

**Resolution Checklist**:
- [ ] Implement circuit breaker pattern
- [ ] Add retry logic with backoff
- [ ] Configure appropriate timeouts
- [ ] Add health checks for dependencies
- [ ] Implement graceful degradation

```yaml
# Dependency timeout configuration
spring:
  cloud:
    circuitbreaker:
      hystrix:
        enabled: true
  http:
    timeout:
      connect: 5000
      read: 30000
```

---

### **Use Case 12: Pod Disruption/Node Issues**

**Symptoms**: Pods evicted, node not ready, resource pressure

**Investigation Checklist**:
- [ ] Check node status and conditions
- [ ] Review pod disruption budgets
- [ ] Check node resource usage
- [ ] Verify cluster autoscaler behavior
- [ ] Review node maintenance schedules

**Commands**:
```bash
# Check node status
kubectl get nodes
kubectl describe node $(kubectl get pod <pod-name> -o jsonpath='{.spec.nodeName}')

# Check pod disruption budgets
kubectl get pdb
kubectl describe pdb <pdb-name>

# Check node resource usage
kubectl top nodes
kubectl describe node <node-name> | grep -A 5 "Allocated resources:"

# Check for node taints/cordoning
kubectl get nodes -o custom-columns="NAME:.metadata.name,TAINTS:.spec.taints"
```

**Resolution Checklist**:
- [ ] Configure appropriate pod disruption budgets
- [ ] Add pod anti-affinity rules
- [ ] Implement graceful shutdown
- [ ] Scale up cluster if needed
- [ ] Review resource requests/limits

```yaml
# Pod disruption budget
apiVersion: policy/v1
kind: PodDisruptionBudget
metadata:
  name: app-pdb
spec:
  minAvailable: 1
  selector:
    matchLabels:
      app: your-app
```

---

### **Use Case 13: Image/Registry Issues**

**Symptoms**: ImagePullBackOff, authentication failures, image not found

**Investigation Checklist**:
- [ ] Check image availability in registry
- [ ] Verify image pull secrets
- [ ] Check registry authentication
- [ ] Review image tag/version
- [ ] Verify network access to registry

**Commands**:
```bash
# Check image pull status
kubectl describe pod <pod-name> | grep -A 5 "Events:"
kubectl get events | grep "Failed to pull image"

# Check image pull secrets
kubectl get secrets | grep regcred
kubectl describe secret <regcred-secret>

# Test registry access
kubectl exec <pod-name> -- docker login <registry-url>
```

**Resolution Checklist**:
- [ ] Update image pull secrets
- [ ] Verify image exists in registry
- [ ] Update image tag/version
- [ ] Configure registry mirror if needed
- [ ] Add retry policy for image pulls

---

### **Use Case 14: Service Mesh/Proxy Issues**

**Symptoms**: Service discovery failures, proxy timeouts, mesh configuration errors

**Investigation Checklist**:
- [ ] Check sidecar injection
- [ ] Verify mesh configuration
- [ ] Review proxy logs
- [ ] Check service mesh policies
- [ ] Verify mutual TLS configuration

**Commands**:
```bash
# Check sidecar status (Istio example)
kubectl get pods <pod-name> -o jsonpath='{.spec.containers[*].name}'
kubectl logs <pod-name> -c istio-proxy

# Check virtual services and destination rules
kubectl get virtualservice
kubectl get destinationrule
kubectl describe virtualservice <vs-name>

# Check mesh policies
kubectl get peerauthentication
kubectl get authorizationpolicy
```

**Resolution Checklist**:
- [ ] Fix sidecar injection configuration
- [ ] Update service mesh policies
- [ ] Configure proper mTLS settings
- [ ] Review traffic routing rules
- [ ] Add mesh-specific health checks

---

### **Use Case 15: Horizontal Pod Autoscaler Issues**

**Symptoms**: Unexpected scaling events, metric collection failures, resource thrashing

**Investigation Checklist**:
- [ ] Check HPA configuration
- [ ] Verify metrics server
- [ ] Review scaling policies
- [ ] Check resource utilization
- [ ] Monitor scaling events

**Commands**:
```bash
# Check HPA status
kubectl get hpa
kubectl describe hpa <hpa-name>

# Check metrics server
kubectl top pods
kubectl get --raw /apis/metrics.k8s.io/v1beta1/nodes
kubectl get --raw /apis/metrics.k8s.io/v1beta1/pods

# Check scaling events
kubectl get events | grep HorizontalPodAutoscaler
```

**Resolution Checklist**:
- [ ] Fix metrics server if broken
- [ ] Adjust HPA thresholds
- [ ] Configure scaling policies
- [ ] Add resource requests/limits
- [ ] Implement custom metrics if needed

```yaml
# HPA configuration
apiVersion: autoscaling/v2
kind: HorizontalPodAutoscaler
metadata:
  name: app-hpa
spec:
  scaleTargetRef:
    apiVersion: apps/v1
    kind: Deployment
    name: your-app
  minReplicas: 2
  maxReplicas: 10
  metrics:
  - type: Resource
    resource:
      name: cpu
      target:
        type: Utilization
        averageUtilization: 70
  behavior:
    scaleDown:
      stabilizationWindowSeconds: 300
```

---

## 📊 **PRODUCTION MONITORING STRATEGY**

### **1. External Monitoring Script (Safe for Production)**

```bash
#!/bin/bash
# production-monitor.sh - NO kubectl exec commands
POD_NAME=$1
NAMESPACE=${2:-default}
LOG_FILE="pod-monitor-$(date +%Y%m%d).log"

echo "Production monitoring for: $POD_NAME" | tee -a $LOG_FILE
while true; do
    TIMESTAMP=$(date)
    echo "=== $TIMESTAMP ===" | tee -a $LOG_FILE
    
    # Pod status (safe)
    kubectl get pod $POD_NAME -o custom-columns="STATUS:.status.phase,RESTARTS:.status.containerStatuses[0].restartCount,READY:.status.containerStatuses[0].ready" | tee -a $LOG_FILE
    
    # Resource usage (safe)
    kubectl top pod $POD_NAME --containers 2>/dev/null | tee -a $LOG_FILE || echo "Metrics not available" | tee -a $LOG_FILE
    
    # Recent events only (safe)
    kubectl get events --field-selector involvedObject.name=$POD_NAME --sort-by='.lastTimestamp' | tail -1 | tee -a $LOG_FILE
    
    # 10-minute intervals for production
    sleep 600
done
```

### **3. Production Log Analysis Patterns**

```bash
# Look for these specific patterns in EXISTING logs:

# 1. Restart timing pattern
kubectl logs <pod-name> --since=168h | grep "Started.*Application.*in" | \
  awk '{print $1" "$2}' | tail -7
# Check if restarts happen at same time daily

# 2. Memory pressure indicators
kubectl logs <pod-name> --since=24h | grep -iE "OutOfMemory|heap|gc.*pause"

# 3. Health check failures (in existing logs)
kubectl logs <pod-name> --since=24h | grep -iE "health.*failed|liveness.*timeout|readiness.*down"

# 4. MongoDB connection patterns
kubectl logs <pod-name> --since=24h | grep -E "mongodb.*timeout|connection.*failed|server.*down"

# 5. Application shutdown signals
kubectl logs <pod-name> --previous | grep -E "SIGTERM|shutdown|graceful.*stop" | tail -10
```

**Key indicators to watch for:**
- **Same restart time daily** → Scheduled task or cron job conflict
- **Memory errors before restart** → Resource limits too low
- **Health check timeouts** → Probes too aggressive  
- **MongoDB timeouts during startup** → Cold start taking too long
- **Graceful shutdown messages** → External termination signal

---

## ⚡ **PRODUCTION-SAFE IMMEDIATE ACTIONS (Next 2 Hours)**

1. **[ ] ZERO-IMPACT analysis first**
   ```bash
   # These commands don't affect running pods
   kubectl describe pod <pod-name> | grep -A 20 "Events:"
   kubectl get events --sort-by='.lastTimestamp' | grep <pod-name> | tail -10
   kubectl get pod <pod-name> -o yaml | grep -A 10 "livenessProbe"
   ```

2. **[ ] Check resource usage trends**
   ```bash
   # External monitoring only
   kubectl top pod <pod-name> --containers
   kubectl describe pod <pod-name> | grep -A 5 -B 5 "Limits:\|Requests:"
   ```

3. **[ ] Review pod restart history**
   ```bash
   kubectl get pod <pod-name> -o yaml | grep "restartCount"
   kubectl describe pod <pod-name> | grep -E "Started:|Finished:|Exit Code:"
   ```

4. **[ ] ONLY IF NECESSARY: Test ONE health endpoint**
   ```bash
   # Single, quick test with timeout
   kubectl exec <pod-name> -- timeout 5 curl -s http://localhost:8080/actuator/health/liveness
   ```

5. **[ ] Apply minimal logging IF restart pattern is confirmed**
   ```bash
   # Stage the config first, deploy during maintenance window
   kubectl apply -f minimal-logging-config.yaml --dry-run=client
   ```

6. **[ ] Schedule change during low-traffic window**
   - Plan deployment for off-peak hours
   - Have rollback ready
   - Monitor for 2-3 restart cycles (2-3 days)

---

## 🚨 **PRODUCTION SAFETY CHECKLIST**

### **Before Making ANY Changes:**

- [ ] **Confirm restart pattern**: Is it exactly 24 hours? Same time daily?
- [ ] **Check if user-impacting**: Are restarts during business hours?
- [ ] **Backup current config**: Save existing deployment.yaml and application.yaml
- [ ] **Test in staging first**: If possible, replicate issue in non-prod
- [ ] **Schedule maintenance window**: Plan changes during low traffic
- [ ] **Alert team**: Notify on-call team of diagnostic activities

### **Change Approval Process:**

```bash
# 1. Prepare changes as files first
cat > minimal-logging.yaml << EOF
# Insert minimal logging config here
EOF

# 2. Validate syntax
kubectl apply -f minimal-logging.yaml --dry-run=client

# 3. Stage for approval
# Get change approval through your process

# 4. Apply during maintenance window
kubectl apply -f minimal-logging.yaml

# 5. Monitor immediately after
kubectl get pods -w
kubectl logs <pod-name> --follow | grep -E "mongo|health|ERROR"
```

### **Rollback Triggers:**

- [ ] **Any new errors** in application logs
- [ ] **Performance degradation** (response time >200ms increase)
- [ ] **Increased restart frequency** (more than daily)
- [ ] **Log volume spike** (>50% increase in log rate)

```bash
# Immediate rollback command
kubectl apply -f original-config-backup.yaml
```

---