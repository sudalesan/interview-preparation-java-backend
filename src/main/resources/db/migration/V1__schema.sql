-- Interview Preparation Platform - schema (MySQL 8.x, InnoDB, utf8mb4)
-- Enum-like columns are VARCHAR + CHECK. Tokens are stored only as SHA-256 hashes.

CREATE TABLE roles (
    id   BIGINT      NOT NULL AUTO_INCREMENT,
    name VARCHAR(30) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_roles_name UNIQUE (name),
    CONSTRAINT ck_roles_name CHECK (name IN ('USER', 'ADMIN'))
) ENGINE=InnoDB;

CREATE TABLE users (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    email                 VARCHAR(254) NOT NULL,
    password_hash         VARCHAR(100) NOT NULL,
    full_name             VARCHAR(120) NOT NULL,
    college               VARCHAR(160) NULL,
    education             VARCHAR(160) NULL,
    graduation_year       INT          NULL,
    technical_skills      VARCHAR(500) NULL,
    career_interests      VARCHAR(500) NULL,
    skill_level           VARCHAR(20)  NOT NULL DEFAULT 'BEGINNER',
    default_study_minutes INT          NOT NULL DEFAULT 120,
    enabled               BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_login_attempts INT          NOT NULL DEFAULT 0,
    locked_until          DATETIME(6)  NULL,
    last_login_at         DATETIME(6)  NULL,
    created_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_skill CHECK (skill_level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')),
    CONSTRAINT ck_users_minutes CHECK (default_study_minutes BETWEEN 15 AND 720)
) ENGINE=InnoDB;

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE RESTRICT
) ENGINE=InnoDB;

-- One row per issued refresh token. Rotation chains tokens in a family; reuse of a revoked token revokes the family.
CREATE TABLE refresh_tokens (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    user_id        BIGINT       NOT NULL,
    token_hash     CHAR(64)     NOT NULL,
    family_id      CHAR(36)     NOT NULL,
    expires_at     DATETIME(6)  NOT NULL,
    revoked_at     DATETIME(6)  NULL,
    replaced_by_id BIGINT       NULL,
    created_ip     VARCHAR(45)  NULL,
    user_agent     VARCHAR(255) NULL,
    created_at     DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_refresh_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_refresh_user (user_id),
    INDEX idx_refresh_family (family_id),
    INDEX idx_refresh_expires (expires_at)
) ENGINE=InnoDB;

CREATE TABLE password_reset_tokens (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    BIGINT      NOT NULL,
    token_hash CHAR(64)    NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at    DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_pwd_reset_hash UNIQUE (token_hash),
    CONSTRAINT fk_pwd_reset_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_pwd_reset_user (user_id)
) ENGINE=InnoDB;

CREATE TABLE learning_preferences (
    id      BIGINT      NOT NULL AUTO_INCREMENT,
    user_id BIGINT      NOT NULL,
    method  VARCHAR(30) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_pref_user_method UNIQUE (user_id, method),
    CONSTRAINT fk_pref_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_pref_method CHECK (method IN ('READING', 'WATCHING', 'CODING', 'QUESTIONS', 'QUIZ', 'PRACTICAL', 'MOCK_INTERVIEW', 'REVISION'))
) ENGINE=InnoDB;

-- ---------- Learning library ----------
CREATE TABLE learning_categories (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(100) NOT NULL,
    slug        VARCHAR(120) NOT NULL,
    description VARCHAR(500) NULL,
    sort_order  INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_lcat_name UNIQUE (name),
    CONSTRAINT uk_lcat_slug UNIQUE (slug)
) ENGINE=InnoDB;

CREATE TABLE learning_topics (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    category_id       BIGINT       NOT NULL,
    title             VARCHAR(160) NOT NULL,
    summary           VARCHAR(500) NULL,
    content           TEXT         NOT NULL,
    difficulty        VARCHAR(20)  NOT NULL,
    estimated_minutes INT          NOT NULL,
    sort_order        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_topic_category FOREIGN KEY (category_id) REFERENCES learning_categories (id) ON DELETE CASCADE,
    CONSTRAINT ck_topic_difficulty CHECK (difficulty IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')),
    CONSTRAINT ck_topic_minutes CHECK (estimated_minutes > 0),
    INDEX idx_topic_category (category_id, sort_order)
) ENGINE=InnoDB;

CREATE TABLE interview_questions (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    category_id   BIGINT      NOT NULL,
    topic_id      BIGINT      NULL,
    question_text TEXT        NOT NULL,
    answer_text   TEXT        NOT NULL,
    explanation   TEXT        NULL,
    difficulty    VARCHAR(20) NOT NULL,
    question_type VARCHAR(20) NOT NULL,
    created_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_question_category FOREIGN KEY (category_id) REFERENCES learning_categories (id) ON DELETE CASCADE,
    CONSTRAINT fk_question_topic FOREIGN KEY (topic_id) REFERENCES learning_topics (id) ON DELETE SET NULL,
    CONSTRAINT ck_question_difficulty CHECK (difficulty IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')),
    CONSTRAINT ck_question_type CHECK (question_type IN ('TECHNICAL', 'HR', 'CODING')),
    INDEX idx_question_category (category_id, difficulty),
    INDEX idx_question_topic (topic_id),
    FULLTEXT INDEX ftx_question_text (question_text)
) ENGINE=InnoDB;

CREATE TABLE bookmarks (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    user_id     BIGINT      NOT NULL,
    question_id BIGINT      NOT NULL,
    created_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_bookmark UNIQUE (user_id, question_id),
    CONSTRAINT fk_bookmark_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_bookmark_question FOREIGN KEY (question_id) REFERENCES interview_questions (id) ON DELETE CASCADE,
    INDEX idx_bookmark_question (question_id)
) ENGINE=InnoDB;

-- Completed-question and weak-topic tracking (one row per user and question).
CREATE TABLE question_progress (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    user_id     BIGINT      NOT NULL,
    question_id BIGINT      NOT NULL,
    completed   BOOLEAN     NOT NULL DEFAULT FALSE,
    weak        BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_qprogress UNIQUE (user_id, question_id),
    CONSTRAINT fk_qprogress_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_qprogress_question FOREIGN KEY (question_id) REFERENCES interview_questions (id) ON DELETE CASCADE,
    INDEX idx_qprogress_user_weak (user_id, weak),
    INDEX idx_qprogress_user_done (user_id, completed)
) ENGINE=InnoDB;

-- ---------- Interviews & study plans ----------
CREATE TABLE interviews (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    user_id      BIGINT       NOT NULL,
    company_name VARCHAR(160) NOT NULL,
    job_role     VARCHAR(160) NOT NULL,
    interview_at DATETIME(6)  NOT NULL,
    type         VARCHAR(20)  NOT NULL,
    location     VARCHAR(255) NULL,
    meeting_link VARCHAR(500) NULL,
    notes        TEXT         NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'SCHEDULED',
    created_at   DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at   DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_interview_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_interview_type CHECK (type IN ('HR', 'TECHNICAL', 'MANAGERIAL', 'CODING', 'SYSTEM_DESIGN', 'OTHER')),
    CONSTRAINT ck_interview_status CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
    INDEX idx_interview_user_date (user_id, interview_at),
    INDEX idx_interview_user_status (user_id, status)
) ENGINE=InnoDB;

CREATE TABLE study_plans (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    user_id       BIGINT       NOT NULL,
    interview_id  BIGINT       NULL,
    title         VARCHAR(160) NOT NULL,
    start_date    DATE         NOT NULL,
    target_date   DATE         NOT NULL,
    daily_minutes INT          NOT NULL,
    skill_level   VARCHAR(20)  NOT NULL,
    subjects      VARCHAR(500) NOT NULL,
    methods       VARCHAR(500) NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_plan_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_plan_interview FOREIGN KEY (interview_id) REFERENCES interviews (id) ON DELETE SET NULL,
    CONSTRAINT ck_plan_skill CHECK (skill_level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')),
    CONSTRAINT ck_plan_status CHECK (status IN ('ACTIVE', 'COMPLETED', 'ARCHIVED')),
    CONSTRAINT ck_plan_minutes CHECK (daily_minutes BETWEEN 15 AND 720),
    CONSTRAINT ck_plan_dates CHECK (target_date > start_date),
    INDEX idx_plan_user_status (user_id, status),
    INDEX idx_plan_interview (interview_id)
) ENGINE=InnoDB;

CREATE TABLE study_plan_tasks (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    plan_id          BIGINT       NOT NULL,
    user_id          BIGINT       NOT NULL,
    topic_id         BIGINT       NULL,
    task_date        DATE         NOT NULL,
    task_type        VARCHAR(20)  NOT NULL,
    title            VARCHAR(200) NOT NULL,
    description      TEXT         NULL,
    duration_minutes INT          NOT NULL,
    sort_order       INT          NOT NULL DEFAULT 0,
    status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    completed_at     DATETIME(6)  NULL,
    created_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_task_plan FOREIGN KEY (plan_id) REFERENCES study_plans (id) ON DELETE CASCADE,
    CONSTRAINT fk_task_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_task_topic FOREIGN KEY (topic_id) REFERENCES learning_topics (id) ON DELETE SET NULL,
    CONSTRAINT ck_task_type CHECK (task_type IN ('STUDY', 'WATCH', 'CODING', 'QUESTIONS', 'QUIZ', 'PRACTICAL', 'MOCK_INTERVIEW', 'REVISION', 'FINAL_REVISION', 'CUSTOM')),
    CONSTRAINT ck_task_status CHECK (status IN ('PENDING', 'COMPLETED')),
    CONSTRAINT ck_task_minutes CHECK (duration_minutes BETWEEN 5 AND 720),
    INDEX idx_task_plan (plan_id, task_date, sort_order),
    INDEX idx_task_user_date (user_id, task_date, status),
    INDEX idx_task_user_completed (user_id, status, completed_at)
) ENGINE=InnoDB;

CREATE TABLE daily_progress (
    id                BIGINT NOT NULL AUTO_INCREMENT,
    user_id           BIGINT NOT NULL,
    progress_date     DATE   NOT NULL,
    planned_minutes   INT    NOT NULL DEFAULT 0,
    completed_minutes INT    NOT NULL DEFAULT 0,
    tasks_total       INT    NOT NULL DEFAULT 0,
    tasks_completed   INT    NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_daily_user_date UNIQUE (user_id, progress_date),
    CONSTRAINT fk_daily_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------- Resume, notifications ----------
-- One resume per user: uploading again replaces the previous file.
CREATE TABLE resumes (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    user_id           BIGINT       NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    stored_filename   CHAR(36)     NOT NULL,
    content_type      VARCHAR(100) NOT NULL,
    file_size         BIGINT       NOT NULL,
    sha256            CHAR(64)     NOT NULL,
    created_at        DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at        DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_resume_user UNIQUE (user_id),
    CONSTRAINT uk_resume_stored UNIQUE (stored_filename),
    CONSTRAINT fk_resume_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_resume_size CHECK (file_size > 0)
) ENGINE=InnoDB;

CREATE TABLE notifications (
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    user_id    BIGINT        NOT NULL,
    type       VARCHAR(30)   NOT NULL,
    title      VARCHAR(160)  NOT NULL,
    message    VARCHAR(1000) NOT NULL,
    is_read    BOOLEAN       NOT NULL DEFAULT FALSE,
    dedup_key  VARCHAR(120)  NOT NULL,
    created_at DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_notification_dedup UNIQUE (user_id, dedup_key),
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_notification_type CHECK (type IN ('INTERVIEW_REMINDER', 'STUDY_REMINDER', 'PENDING_TASKS', 'MISSED_TASKS', 'SECURITY', 'SYSTEM')),
    INDEX idx_notification_user (user_id, is_read, created_at)
) ENGINE=InnoDB;

INSERT INTO roles (name) VALUES ('USER'), ('ADMIN');
