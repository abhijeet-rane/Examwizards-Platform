# System Architecture — ExamWizards

## 1. High-Level Architecture (Implemented vs. Proposed)
ExamWizards follows a **Modular Monolith** architecture for core transactional domains paired with an isolated **Node.js AI Chatbot** service.

```mermaid
flowchart LR
    Client["React 18 + TS SPA<br/>(Vite / Tailwind / MUI)"]
    Nginx["Nginx Reverse Proxy<br/>(:3000)"]
    API["Spring Boot 2.7 API<br/>(:8080, Stateless JWT)"]
    Chat["Express 5 Chatbot<br/>(:5000, Stateless)"]
    MySQL[("MySQL 8<br/>(:3306, Primary DB)")]
    Redis[("Redis 7<br/>(:6379, Cache-Aside)")]
    Razorpay["Razorpay API"]
    SMTP["Gmail SMTP<br/>(@Async)"]
    Gemini["Google Gemini 2.5 Flash"]

    Client --> Nginx
    Nginx --> API
    Client --> Chat
    API -->|JPA / HikariCP| MySQL
    API -->|Cache-Aside / Fallback| Redis
    API -->|Order & HMAC Verify| Razorpay
    API -->|Non-blocking Email| SMTP
    Chat --> Gemini

    subgraph Proposed ["Proposed Future Extensions (Not Implemented)"]
        CDN["CloudFront CDN + WAF"]
        RDS["Managed Multi-AZ RDS"]
    end
```

## 2. Architectural Justifications
- **Why Modular Monolith over Microservices**: `User`, `Course`, `Enrollment`, `Exam`, and `Result` share tight ACID transaction boundaries. Keeping them in one Spring Boot process avoids distributed Saga/2PC complexity while preserving clean package boundaries (`Controller -> Service -> Repository -> Entity`).
- **Why Separate `chatbot/` Service**: `@google/genai` has a native Node.js SDK, and isolating LLM network latency prevents slow AI calls from exhausting Tomcat HTTP worker threads.
