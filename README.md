# CodeReview AI — Developer Guide

## Project Structure

```
codereview-ai/
├── auth-service/                          ← Spring Boot — Firebase auth + user storage
│   ├── src/main/java/com/codereview/auth/
│   │   ├── AuthServiceApplication.java    ← @SpringBootApplication entry point
│   │   ├── config/
│   │   │   ├── FirebaseConfig.java        ← Initialize Firebase Admin SDK
│   │   │   ├── MongoConfig.java           ← @EnableMongoAuditing
│   │   │   └── SecurityConfig.java        ← Spring Security filter chain
│   │   ├── controller/
│   │   │   └── AuthController.java        ← POST /api/auth/firebase-login, GET /api/users/**
│   │   ├── dao/mongo/
│   │   │   └── UserRepository.java        ← MongoRepository<User, String>
│   │   ├── dto/
│   │   │   ├── request/FirebaseLoginRequest.java
│   │   │   └── response/{AuthResponse, UserResponse}.java
│   │   ├── exception/
│   │   │   ├── GlobalExceptionHandler.java ← @RestControllerAdvice (RFC 7807)
│   │   │   └── UserNotFoundException.java
│   │   ├── model/
│   │   │   └── User.java                  ← @Document(collection = "users")
│   │   ├── security/
│   │   │   └── JwtTokenProvider.java      ← Generate + validate JWTs
│   │   └── service/
│   │       ├── UserService.java           ← Interface
│   │       └── impl/UserServiceImpl.java  ← @Service implementation
│   ├── src/main/resources/
│   │   └── application.yml
│   └── Dockerfile
│
├── webhook-service/                       ← Spring Boot — webhook processing
│   ├── src/main/java/com/codereview/webhook/
│   │   ├── WebhookServiceApplication.java
│   │   ├── client/
│   │   │   ├── AnalyzerClient.java        ← Calls Python service (load balanced)
│   │   │   └── GitHubApiClient.java       ← Fetches file content from GitHub
│   │   ├── config/
│   │   │   ├── AppConfig.java             ← Thread pool for @Async
│   │   │   ├── RestClientConfig.java      ← @LoadBalanced + plain RestClient beans
│   │   │   └── SecurityConfig.java
│   │   ├── controller/
│   │   │   └── WebhookController.java     ← POST /api/webhook/github, GET /api/reviews/**
│   │   ├── dao/
│   │   │   ├── mongo/ReviewRepository.java
│   │   │   └── redis/AnalysisCacheDao.java ← Redis cache operations
│   │   ├── dto/
│   │   │   ├── request/{GitHubPushPayload, AnalysisRequest}.java
│   │   │   └── response/AnalysisResult.java
│   │   ├── model/
│   │   │   └── Review.java                ← @Document(collection = "reviews")
│   │   ├── security/
│   │   │   ├── GitHubSignatureVerifier.java ← HMAC-SHA256 webhook verification
│   │   │   └── JwtAuthenticationFilter.java ← Validates JWT on every request
│   │   └── service/
│   │       ├── WebhookService.java         ← Interface
│   │       ├── UserResolverService.java    ← Calls auth-service to resolve repo owner
│   │       └── impl/WebhookServiceImpl.java ← Full pipeline orchestration
│   ├── src/main/resources/application.yml
│   └── Dockerfile
│
├── k8s/
│   ├── namespace.yaml
│   ├── config.yaml           ← ConfigMap + Secrets
│   ├── webhook-service.yaml
│   ├── analyzer-service.yaml
│   └── redis.yaml
│
└── docker-compose.yml        ← Local development
```

---

## Architecture Explained

### Auth Flow (Question 1)

```
Frontend (React)
    │
    ├─ 1. User clicks "Sign in with Google"
    ├─ 2. Firebase SDK handles Google OAuth entirely client-side
    ├─ 3. Firebase returns an ID token to React
    │
    └─► POST /api/auth/firebase-login  {firebaseIdToken: "eyJhb..."}
            │
            ├─ FirebaseAuth.verifyIdToken() → calls Firebase servers
            ├─ Extract: uid, email, name, picture, provider
            ├─ MongoDB upsert: create if new, update if existing
            └─► Return: {accessToken: "our-own-jwt", userId, email, roles}

React stores "our-own-jwt" in memory (or HttpOnly cookie) and sends it as:
    Authorization: Bearer <our-jwt>
on every subsequent request.
```

### Webhook → Analysis Flow (Question 2)

```
Developer pushes to GitHub
    │
    └─► POST /api/webhook/github (webhook-service)
            │
            ├─ 1. Verify HMAC-SHA256 signature (reject if invalid)
            ├─ 2. Return HTTP 200 IMMEDIATELY (@Async)
            │
            └─► Background thread:
                    │
                    ├─ 3. Extract changed .py files from payload
                    ├─ 4. Call auth-service: GET /api/users/github/{login} → userId
                    ├─ 5. Get GitHub token for userId
                    │
                    └─► For each .py file:
                            ├─ 6. Fetch file content via GitHub Contents API
                            ├─ 7. SHA-256 hash the content
                            ├─ 8. Check Redis: analysis:{hash}
                            │       └─ HIT → use cached result
                            │       └─ MISS → call Python analyzer service
                            ├─ 9. Store result in Redis (TTL: 1h)
                            └─ 10. Save Review document in MongoDB
```

### Service Discovery Flow (Question 3)

```
webhook-service wants to call analyzer-service:

  RestClient.post()
    .uri("http://analyzer-service/analyze")  ← Consul service name, NOT an IP
    .body(request)
    ...

Spring Cloud LoadBalancer intercepts:
  1. Asks Consul: "What instances of 'analyzer-service' are running?"
  2. Consul returns: ["10.0.0.5:5000", "10.0.0.6:5000", "10.0.0.7:5000"]
  3. LoadBalancer picks one (round-robin)
  4. Request goes to the picked instance

If one instance dies → Consul stops returning it → no traffic sent to it.
If 2 more instances start → Consul includes them → load distributed automatically.
```

---

## Setup Steps

### 1. Firebase Setup
```
1. Go to https://console.firebase.google.com
2. Create a project (or use existing)
3. Project Settings → Service Accounts → Generate new private key
4. Save as: auth-service/src/main/resources/firebase-service-account.json
5. IMPORTANT: Add this file to .gitignore
6. Set FIREBASE_PROJECT_ID in your .env file
```

### 2. Environment Variables
```bash
# Create .env file in project root
cat > .env << 'EOF'
JWT_SECRET=your-very-long-secret-key-at-least-32-characters-long
GITHUB_WEBHOOK_SECRET=your-github-webhook-secret
FIREBASE_PROJECT_ID=your-firebase-project-id
MONGODB_URI=mongodb://mongodb:27017/codereview
EOF
```

### 3. Local Development
```bash
# Start all services
docker-compose up --build

# Services available at:
#   auth-service:    http://localhost:8081
#   webhook-service: http://localhost:8080
#   Consul UI:       http://localhost:8500
#   MongoDB:         localhost:27017
#   Redis:           localhost:6379
```

### 4. Expose webhook locally (for GitHub to reach you)
```bash
# Install ngrok (https://ngrok.com)
ngrok http 8080

# Copy the https URL (e.g., https://abc123.ngrok.io)
# Set it as your webhook URL in GitHub:
#   Repo Settings → Webhooks → Add webhook
#   Payload URL: https://abc123.ngrok.io/api/webhook/github/v2
#   Content type: application/json
#   Secret: (same as GITHUB_WEBHOOK_SECRET in .env)
#   Events: "Just the push event"
```

### 5. Kubernetes Deployment
```bash
# Apply in order:
kubectl apply -f k8s/config.yaml          # Namespace + ConfigMap + Secrets
kubectl apply -f k8s/redis.yaml           # Redis StatefulSet
kubectl apply -f k8s/analyzer-service.yaml
kubectl apply -f k8s/webhook-service.yaml

# Scale analyzer horizontally:
kubectl scale deployment analyzer-service --replicas=5 -n codereview

# Check service discovery:
kubectl get pods -n codereview
kubectl logs -l app=webhook-service -n codereview
```

### 6. Test the webhook endpoint
```bash
# Test HMAC signature generation and verify endpoint:
SECRET="your-webhook-secret"
PAYLOAD='{"ref":"refs/heads/main","after":"abc123","commits":[{"added":["main.py"],"modified":[],"removed":[]}],"repository":{"id":1,"full_name":"octocat/test","owner":{"login":"octocat"}},"pusher":{"name":"octocat"}}'

SIG=$(echo -n "$PAYLOAD" | openssl dgst -sha256 -hmac "$SECRET" | awk '{print "sha256="$2}')

curl -X POST http://localhost:8080/api/webhook/github/v2 \
  -H "X-GitHub-Event: push" \
  -H "X-Hub-Signature-256: $SIG" \
  -H "Content-Type: application/json" \
  -d "$PAYLOAD"
```

---

## Key Design Decisions

| Decision | Why |
|----------|-----|
| Firebase UID as MongoDB `_id` | No secondary index needed; O(1) lookup by UID |
| @Async webhook processing | GitHub needs HTTP 200 in <10s; analysis takes 30s |
| Two RestClient beans | @LoadBalanced breaks for external URLs (github.com) |
| SHA-256 hash as cache key | Identical content across commits shares one cache entry |
| Review per file, not per commit | Granular history; each file has its own score timeline |
| JWT validated locally in each service | No network hop needed; stateless; faster |
| Consul service discovery | Service names in config, not IPs; works with K8s scaling |
