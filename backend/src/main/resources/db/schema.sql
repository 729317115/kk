CREATE TABLE IF NOT EXISTS planning_task (
    task_id VARCHAR(64) PRIMARY KEY,
    task_type VARCHAR(32),
    status VARCHAR(32),
    request_summary VARCHAR(512),
    error_message VARCHAR(1000),
    submitted_at DATETIME(6),
    started_at DATETIME(6),
    completed_at DATETIME(6),
    latency_ms BIGINT NOT NULL DEFAULT 0,
    result_json LONGTEXT
);

CREATE TABLE IF NOT EXISTS conversation_memory (
    session_id VARCHAR(64) PRIMARY KEY,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    memory_json LONGTEXT
);

CREATE TABLE IF NOT EXISTS agent_execution_record (
    execution_id VARCHAR(64) PRIMARY KEY,
    task_id VARCHAR(64),
    agent_name VARCHAR(100),
    status VARCHAR(32),
    planning_state_before VARCHAR(64),
    planning_state_after VARCHAR(64),
    input_summary VARCHAR(1000),
    output_summary VARCHAR(1000),
    error_message VARCHAR(1000),
    started_at DATETIME(6),
    ended_at DATETIME(6),
    latency_ms BIGINT NOT NULL DEFAULT 0,
    record_json LONGTEXT,
    INDEX idx_agent_execution_task_id (task_id),
    INDEX idx_agent_execution_started_at (started_at)
);

CREATE TABLE IF NOT EXISTS final_plan (
    task_id VARCHAR(64) PRIMARY KEY,
    session_id VARCHAR(64),
    planning_state VARCHAR(64),
    created_at DATETIME(6),
    plan_json LONGTEXT,
    INDEX idx_final_plan_session_id (session_id)
);
