# Deployment & Verification Guide — ExamWizards

## 1. Local Multi-Container Stack (Docker Compose)
1. Copy `.env.example` to `.env` and fill in `JWT_SECRET` (>=32 chars), `GENAI_API_KEY`, `RAZORPAY_*`, and `EMAIL_*`.
2. Start all services (MySQL 8, Redis 7, Spring Boot API, Gemini Chatbot, Nginx Frontend):
   ```bash
   docker compose up -d --build
   ```
3. Check container status and health:
   ```bash
   docker compose ps
   ```
4. Inspect logs:
   ```bash
   docker compose logs -f backend
   docker compose logs -f chatbot
   ```

## 2. Verifying Redis & Actuator Health
- **Redis Ping & Keys**:
  ```bash
  docker exec examport-redis redis-cli ping
  docker exec examport-redis redis-cli KEYS "*"
  ```
- **Actuator Health & Probes**:
  ```bash
  curl http://localhost:8080/actuator/health
  curl http://localhost:8080/actuator/health/liveness
  curl http://localhost:8080/actuator/health/readiness
  ```
- **Swagger / OpenAPI**: Open `http://localhost:8080/swagger-ui.html`.

## 3. Kubernetes Deployment & Probes (`deployment/` & `services/`)
- **Probe Distinction**:
  - `startupProbe` (`/actuator/health/liveness`, 60s budget): Prevents kubelet from killing a slow-starting Spring Boot JVM.
  - `readinessProbe` (`/actuator/health/readiness`): Controls whether `examwizards-service` routes traffic to the pod.
  - `livenessProbe` (`/actuator/health/liveness`): Checks JVM/app liveness without restarting the pod on transient external Redis/SMTP blips.
- **Apply & Verify**:
  ```bash
  kubectl apply -f deployment/configmap.yaml
  kubectl apply -f deployment/deployment.yaml
  kubectl apply -f services/service.yaml
  kubectl rollout status deployment/examwizards-api
  kubectl get pods -l app=examwizards
  ```
- **Demonstrate Rolling Update**:
  ```bash
  kubectl set image deployment/examwizards-api examwizards-api=abhijeetrane204/examwizards-api:1.0.1
  kubectl rollout status deployment/examwizards-api
  ```
