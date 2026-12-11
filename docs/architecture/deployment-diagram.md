# Deployment Diagram — ExamWizards

```mermaid
flowchart TB
    subgraph DockerCompose ["Local / Demo Docker Compose (examport-network)"]
        FE["examport-frontend<br/>nginx:alpine (:3000)"]
        BE["examport-backend<br/>eclipse-temurin:17-jre-alpine (:8080)<br/>Non-root appuser + Actuator"]
        CB["examport-chatbot<br/>node:20-alpine (:5000)"]
        DB[("examport-mysql<br/>mysql:8.0 (:3306)")]
        RD[("examport-redis<br/>redis:7-alpine (:6379)")]
    end

    FE -->|/api/*| BE
    FE -->|/api/ask| CB
    BE --> DB
    BE --> RD

    subgraph K8s ["Kubernetes Manifests (deployment/ & services/)"]
        SVC["examwizards-service (ClusterIP :8080)"]
        DEP["examwizards-api Deployment (replicas: 2, RollingUpdate)<br/>startupProbe + readinessProbe + livenessProbe"]
        CM["ConfigMap: examwizards-config"]
        SEC["Secret: examwizards-secrets"]
        SVC --> DEP
        DEP -.-> CM
        DEP -.-> SEC
    end
```
