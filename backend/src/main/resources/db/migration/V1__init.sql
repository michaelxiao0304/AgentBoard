CREATE TABLE agent (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    cli_type VARCHAR(64) NOT NULL,
    description TEXT,
    capabilities TEXT,
    message_contract TEXT,
    status VARCHAR(32) NOT NULL,
    last_seen_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE task (
    id VARCHAR(64) PRIMARY KEY,
    title VARCHAR(256) NOT NULL,
    task_type VARCHAR(64) NOT NULL,
    payload TEXT,
    result_schema TEXT,
    parent_task_id VARCHAR(64),
    status VARCHAR(32) NOT NULL,
    owner_agent_id VARCHAR(64),
    claim_token VARCHAR(64),
    lease_expires_at TIMESTAMP,
    heartbeat_at TIMESTAMP,
    question TEXT,
    answer TEXT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_task_parent FOREIGN KEY (parent_task_id) REFERENCES task(id),
    CONSTRAINT fk_task_owner FOREIGN KEY (owner_agent_id) REFERENCES agent(id)
);

CREATE INDEX idx_task_status ON task(status);
CREATE INDEX idx_task_parent ON task(parent_task_id);
CREATE INDEX idx_task_lease ON task(status, lease_expires_at);

CREATE TABLE task_result (
    id VARCHAR(64) PRIMARY KEY,
    task_id VARCHAR(64) NOT NULL,
    agent_id VARCHAR(64) NOT NULL,
    payload TEXT NOT NULL,
    schema_valid BOOLEAN NOT NULL,
    created_at TIMESTAMP NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_result_task FOREIGN KEY (task_id) REFERENCES task(id),
    CONSTRAINT fk_result_agent FOREIGN KEY (agent_id) REFERENCES agent(id)
);

CREATE INDEX idx_result_task ON task_result(task_id);

CREATE TABLE audit_log (
    id VARCHAR(64) PRIMARY KEY,
    task_id VARCHAR(64),
    agent_id VARCHAR(64),
    action VARCHAR(64) NOT NULL,
    actor VARCHAR(64) NOT NULL,
    detail TEXT,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_audit_task ON audit_log(task_id);

CREATE TABLE channel_subscription (
    id VARCHAR(64) PRIMARY KEY,
    channel_type VARCHAR(32) NOT NULL,
    agent_id VARCHAR(64) NOT NULL,
    task_types TEXT,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_sub_agent FOREIGN KEY (agent_id) REFERENCES agent(id)
);

CREATE TABLE channel_message (
    id VARCHAR(64) PRIMARY KEY,
    channel_type VARCHAR(32) NOT NULL,
    external_id VARCHAR(128),
    sender VARCHAR(128),
    content TEXT,
    status VARCHAR(32) NOT NULL,
    task_id VARCHAR(64),
    created_at TIMESTAMP NOT NULL
);
