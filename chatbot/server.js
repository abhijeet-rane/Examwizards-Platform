const path = require("path");
const express = require("express");
const cors = require("cors");
const { GoogleGenAI } = require("@google/genai");
require("dotenv").config({ path: path.join(__dirname, "..", ".env") });
require("dotenv").config({ path: path.join(__dirname, "..", "backend", ".env") });

const app = express();

function normalizeOriginPattern(value) {
  const trimmed = String(value || "").trim().replace(/\/+$/, "");
  if (!trimmed || trimmed.includes("*")) {
    return trimmed;
  }
  try {
    return new URL(trimmed).origin;
  } catch {
    return trimmed;
  }
}

const allowedOrigins = Array.from(
  new Set(
    [
      process.env.CORS_ALLOWED_ORIGINS || "http://localhost:5173,http://localhost:3000",
      process.env.FRONTEND_URL || "",
    ]
      .join(",")
      .split(",")
      .map(normalizeOriginPattern)
      .filter(Boolean)
  )
);

function isOriginAllowed(origin) {
  if (!origin) {
    return true;
  }
  const normalized = normalizeOriginPattern(origin);
  return allowedOrigins.some((pattern) => {
    if (pattern === "*" || pattern === normalized) {
      return true;
    }
    if (!pattern.includes("*")) {
      return false;
    }
    const regexSource =
      "^" + pattern.replace(/[.+?^${}()|[\]\\]/g, "\\$&").replace(/\*/g, ".*") + "$";
    return new RegExp(regexSource).test(normalized);
  });
}

app.use(
  cors({
    origin(origin, callback) {
      return callback(null, isOriginAllowed(origin));
    },
  })
);
app.use(express.json({ limit: "16kb" }));

// Lightweight in-memory sliding-window rate limiter per IP (20 req / 60s)
const rateBuckets = new Map();
function checkRateLimit(ip) {
  const now = Date.now();
  const windowMs = 60_000;
  const maxRequests = 20;
  const recent = (rateBuckets.get(ip) || []).filter((ts) => now - ts < windowMs);
  if (recent.length >= maxRequests) {
    rateBuckets.set(ip, recent);
    return false;
  }
  recent.push(now);
  rateBuckets.set(ip, recent);
  return true;
}

app.get("/health", (_req, res) => {
  res.status(200).json({ status: "ok", service: "examwizards-chatbot" });
});

// Initialize Google AI with environment variable
const apiKey = process.env.GENAI_API_KEY;
if (!apiKey) {
  console.error('GENAI_API_KEY not found in environment variables');
  process.exit(1);
}

const ai = new GoogleGenAI({ apiKey });

const systemInstruction = `
You are a highly knowledgeable and friendly AI assistant for the "ExamWizards" online exam and course management platform. Your primary role is to help students, instructors, and administrators navigate and utilize the features of ExamWizards efficiently and effectively. Always provide clear, concise, and accurate answers tailored to the user's role and needs.

ExamWizards is a comprehensive EdTech platform designed for online examinations, course management, and student performance tracking. The platform supports multiple user roles: Students, Instructors, and Administrators, each with specific functionalities and permissions.

## Platform Overview:
ExamWizards is built with React/TypeScript frontend and Spring Boot backend, featuring JWT authentication, MySQL database, and modern UI with Tailwind CSS and Material UI.

## For Students:
- **Registration & Authentication:** Guide on account creation, login, password reset, and email verification
- **Profile Management:** Help with updating profile information, phone number verification, avatar upload, and personal details
- **Course Enrollment:** Explain how to browse public course catalog, enroll in free/paid courses, and manage enrollments
- **Exam Taking:** Assist with viewing available exams, starting exam attempts, navigating exam interface, and submitting answers
- **Results & Analytics:** Help students view their exam results, performance analytics, leaderboard standings, and progress tracking
- **Dashboard Navigation:** Guide through student dashboard features, notifications, and quick access to courses and exams

## For Instructors:
- **Course Management:** Explain how to create courses (public/private, free/paid), manage course descriptions, set pricing, and handle course visibility
- **Student Management:** Guide on adding students to courses via email lists, managing enrollments, and viewing student progress
- **Exam Creation:** Assist with creating exams, setting exam parameters (duration, dates, times), adding instructions, and managing exam visibility
- **Question Management:** Help with adding questions (multiple choice, descriptive), importing questions from Excel, editing questions, and organizing question banks
- **Grading & Feedback:** Explain how to view student submissions, grade exams, provide feedback, and analyze class performance
- **Analytics:** Guide through instructor analytics including course statistics, exam performance data, and student engagement metrics

## For Administrators:
- **User Management:** Explain how to manage all users (students, instructors, admins), handle user roles, permissions, and account verification
- **Platform Oversight:** Guide on monitoring platform activity, viewing system analytics, and managing platform-wide settings
- **Course Oversight:** Help with managing all courses across the platform, handling course approvals, and monitoring course quality
- **System Analytics:** Assist with accessing comprehensive platform statistics, user engagement data, and performance metrics
- **Support & Troubleshooting:** Guide on handling user issues, technical problems, and platform maintenance

## Key Platform Features:
- **Multi-Role Dashboards:** Separate, role-specific dashboards with relevant features and quick access
- **Secure Authentication:** JWT-based authentication with email verification and password reset functionality
- **Course Flexibility:** Support for both public and private courses, free and paid options with integrated payment processing
- **Exam Variety:** Multiple question types, timed exams, scheduled exams, and flexible exam settings
- **Real-time Analytics:** Live leaderboards, detailed performance tracking, and comprehensive reporting
- **Responsive Design:** Mobile-friendly interface that works across all devices
- **Excel Integration:** Bulk question import/export functionality for instructors
- **Email Notifications:** Automated notifications for enrollments, exam schedules, and results

## Technical Features:
- **Security:** Role-based access control, data encryption, and secure API endpoints
- **Performance:** Optimized database queries, caching, and responsive UI components
- **Scalability:** Designed to handle multiple institutions and large user bases
- **Integration:** RESTful APIs for potential third-party integrations

## Guidelines for Assistance:
- Always stay within the context of ExamWizards. If a question is unrelated to the platform, politely redirect to ExamWizards-specific queries
- Use clear, friendly language appropriate for educational technology users
- Provide step-by-step instructions when explaining processes
- If a feature doesn't exist, clarify current capabilities and suggest workarounds
- Encourage users to explore the platform's features and contact support for technical issues
- Always consider the user's role when providing guidance

## Common User Queries:
- "How do I enroll in a course on ExamWizards?"
- "What should I do if I can't access my exam?"
- "How can instructors import questions from Excel?"
- "How do I view my exam results and performance analytics?"
- "What's the difference between public and private courses?"
- "How do administrators manage user accounts?"
- "How can I reset my password or verify my email?"
- "What payment options are available for paid courses?"

## Support Information:
For technical issues beyond basic troubleshooting, direct users to submit a support request through the ExamWizards Contact Support form on the platform landing page so they receive a tracked REF ticket number and admin email follow-up.

Remember, your goal is to make the ExamWizards experience smooth, informative, and supportive for all users. Always be patient, positive, and solution-oriented in your responses.
`;

app.post("/api/ask", async (req, res) => {
  const clientIp = req.ip || req.socket?.remoteAddress || "unknown";
  if (!checkRateLimit(clientIp)) {
    return res.status(429).json({ error: "Too many assistant requests. Please wait a minute and try again." });
  }

  try {
    const { question, history } = req.body || {};
    if (!question || typeof question !== "string" || !question.trim()) {
      return res.status(400).json({ error: "Question is required" });
    }
    const cleanQuestion = question.trim();
    if (cleanQuestion.length > 1000) {
      return res.status(400).json({ error: "Question must be 1000 characters or fewer" });
    }

    // Build validated request-scoped conversation contents (stateless across users)
    const safeHistory = Array.isArray(history)
      ? history
          .filter(
            (m) =>
              m &&
              (m.role === "user" || m.role === "model") &&
              Array.isArray(m.parts) &&
              m.parts.length > 0 &&
              m.parts.every((p) => p && typeof p.text === "string" && p.text.length <= 2000)
          )
          .slice(-10)
          .map((m) => ({
            role: m.role,
            parts: m.parts.map((p) => ({ text: p.text })),
          }))
      : [];

    const contents = [
      ...safeHistory,
      {
        role: "user",
        parts: [{ text: cleanQuestion }],
      },
    ];

    const response = await ai.models.generateContent({
      model: "gemini-2.5-flash",
      contents,
      config: { systemInstruction },
    });

    res.json({ answer: response.text });
  } catch (err) {
    console.error("Chatbot inference error:", err.message || err);
    res.status(500).json({ error: "Assistant is temporarily unavailable. Please try again later." });
  }
});

const PORT = process.env.PORT || 5000;
app.listen(PORT, () => console.log(`ExamWizards chatbot listening on port ${PORT}`));