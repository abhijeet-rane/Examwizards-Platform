-- =============================================================================
-- Incremental non-destructive migration: add AI Proctoring tables to existing
-- ExamWizards MySQL 8 / Azure Database for MySQL databases (ddl-auto=validate).
-- Safe to run multiple times (CREATE TABLE IF NOT EXISTS).
-- =============================================================================

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS exam_proctoring_config (
    exam_id BIGINT NOT NULL,
    proctoring_enabled BIT(1) NOT NULL DEFAULT b'0',
    proctoring_status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED',
    allow_reading_aloud BIT(1) NOT NULL DEFAULT b'0',
    require_face_verification BIT(1) NOT NULL DEFAULT b'1',
    snapshot_interval_sec INT NOT NULL DEFAULT 120,
    started_by_user_id BIGINT NULL,
    started_at DATETIME(6) NULL,
    ended_at DATETIME(6) NULL,
    weights_json TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (exam_id),
    KEY idx_epc_enabled_status (proctoring_enabled, proctoring_status),
    CONSTRAINT fk_epc_exam FOREIGN KEY (exam_id) REFERENCES exam (exam_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_face_embeddings (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    embedding_json TEXT NOT NULL,
    model_name VARCHAR(64) NOT NULL DEFAULT 'buffalo_s',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_face_embedding_user (user_id),
    CONSTRAINT fk_face_embedding_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS proctoring_sessions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    version BIGINT NOT NULL DEFAULT 0,
    session_uid VARCHAR(64) NOT NULL,
    exam_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    consent_accepted_at DATETIME(6) NOT NULL,
    risk_score INT NOT NULL DEFAULT 0,
    risk_level VARCHAR(10) NOT NULL DEFAULT 'LOW',
    tab_switch_count INT NOT NULL DEFAULT 0,
    active_alert_count INT NOT NULL DEFAULT 0,
    last_thumbnail_url VARCHAR(512) NULL,
    last_heartbeat_at DATETIME(6) NULL,
    started_at DATETIME(6) NOT NULL,
    ended_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_proctoring_session_uid (session_uid),
    UNIQUE KEY uk_proctoring_session_exam_student (exam_id, student_id),
    KEY idx_ps_exam_status (exam_id, status),
    KEY idx_ps_exam_risk (exam_id, risk_level, risk_score),
    KEY idx_ps_student (student_id),
    CONSTRAINT fk_ps_exam FOREIGN KEY (exam_id) REFERENCES exam (exam_id) ON DELETE CASCADE,
    CONSTRAINT fk_ps_student FOREIGN KEY (student_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS proctoring_events (
    id BIGINT NOT NULL AUTO_INCREMENT,
    event_uid VARCHAR(64) NOT NULL,
    session_id BIGINT NOT NULL,
    module VARCHAR(32) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    confidence DOUBLE NOT NULL DEFAULT 1,
    severity VARCHAR(16) NOT NULL DEFAULT 'low',
    weight_applied INT NOT NULL DEFAULT 0,
    evidence_url VARCHAR(512) NULL,
    details_json TEXT NULL,
    review_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    occurred_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_proctoring_event_uid (event_uid),
    KEY idx_pe_session_occurred (session_id, occurred_at),
    KEY idx_pe_session_status (session_id, review_status),
    CONSTRAINT fk_pe_session FOREIGN KEY (session_id) REFERENCES proctoring_sessions (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS proctor_actions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    exam_id BIGINT NOT NULL,
    session_id BIGINT NULL,
    event_id BIGINT NULL,
    acted_by_user_id BIGINT NOT NULL,
    acted_by_role VARCHAR(20) NOT NULL,
    action_type VARCHAR(32) NOT NULL,
    reason VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_pa_exam_created (exam_id, created_at),
    KEY idx_pa_session_created (session_id, created_at),
    CONSTRAINT fk_pa_exam FOREIGN KEY (exam_id) REFERENCES exam (exam_id) ON DELETE CASCADE,
    CONSTRAINT fk_pa_session FOREIGN KEY (session_id) REFERENCES proctoring_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_pa_event FOREIGN KEY (event_id) REFERENCES proctoring_events (id) ON DELETE SET NULL,
    CONSTRAINT fk_pa_actor FOREIGN KEY (acted_by_user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS proctor_appeals (
    id BIGINT NOT NULL AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    exam_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    appeal_text TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reviewed_by_user_id BIGINT NULL,
    review_comment VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL,
    reviewed_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_proctor_appeal_session (session_id),
    KEY idx_pap_exam_status (exam_id, status),
    KEY idx_pap_student (student_id),
    CONSTRAINT fk_pap_session FOREIGN KEY (session_id) REFERENCES proctoring_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_pap_exam FOREIGN KEY (exam_id) REFERENCES exam (exam_id) ON DELETE CASCADE,
    CONSTRAINT fk_pap_student FOREIGN KEY (student_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
