# Component & Deployment Diagrams — ExamWizards

## 1. Component Diagram
```mermaid
flowchart TB
    subgraph Frontend ["frontend/src/"]
        AuthCtx["AuthContext & ProtectedRoute"]
        ApiSvc["ApiService (Axios + JWT Interceptors)"]
        Pages["Role Pages (Student / Instructor / Admin)"]
        UI["ConfirmModal & LoadingStates"]
    end

    subgraph Backend ["backend/com.ExamPort.ExamPort/"]
        Sec["SecurityConfig & JwtAuthenticationFilter"]
        Ctrl["Controllers (Auth, Course, ApiExam, Result, Enrollment, Review, Contact)"]
        Svc["Services (CourseCatalog, Payment, Enrollment, Task, Email @Async, Statistics)"]
        Repo["Spring Data JPA Repositories"]
        Ex["GlobalExceptionHandler (@RestControllerAdvice)"]
    end

    AuthCtx --> ApiSvc
    Pages --> UI
    Pages --> ApiSvc
    ApiSvc --> Sec
    Sec --> Ctrl
    Ctrl --> Svc
    Svc --> Repo
    Ctrl --> Ex
```

## 2. Deployment Architecture (Docker Compose & Kubernetes)
- **Local Multi-Container (`docker-compose.yml`)**: `examport-mysql` (`mysql:8.0`, healthcheck) + `examport-redis` (`redis:7-alpine`, healthcheck) -> `examport-backend` (non-root `appuser`, `:8080`) + `examport-chatbot` (`:5000`) -> `examport-frontend` (Nginx, `:3000`).
- **Kubernetes (`deployment/deployment.yaml`, `deployment/configmap.yaml`, `services/service.yaml`)**: `examwizards-api` Deployment (`replicas: 2`, `RollingUpdate`, `startupProbe`, `readinessProbe`, `livenessProbe` on `/actuator/health/*`, resource requests/limits) fronted by `examwizards-service` (`ClusterIP:8080`).
