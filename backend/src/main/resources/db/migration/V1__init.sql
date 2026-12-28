CREATE TABLE sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_sys_user_username UNIQUE (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE order_main (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_no VARCHAR(64) NOT NULL,
    buyer_name VARCHAR(100) NOT NULL,
    buyer_phone VARCHAR(40) NOT NULL,
    pay_status VARCHAR(20) NOT NULL,
    order_status VARCHAR(20) NOT NULL,
    paid_amount DECIMAL(12,2) NOT NULL,
    logistics_no VARCHAR(100) NULL,
    logistics_status VARCHAR(100) NULL,
    remark VARCHAR(1000) NULL,
    created_by BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_order_no UNIQUE (order_no),
    INDEX idx_order_status (order_status),
    INDEX idx_order_buyer (buyer_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE order_item (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    line_no INT NOT NULL,
    product_name VARCHAR(200) NOT NULL,
    quantity INT NOT NULL,
    unit_price DECIMAL(12,2) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    INDEX idx_order_item_order (order_id),
    CONSTRAINT fk_order_item_order FOREIGN KEY (order_id) REFERENCES order_main(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE rule_doc (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    title VARCHAR(200) NOT NULL,
    content MEDIUMTEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_by BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    INDEX idx_rule_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE rule_segment (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    rule_id BIGINT NOT NULL,
    segment_no INT NOT NULL,
    content TEXT NOT NULL,
    embedding_json MEDIUMTEXT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME NOT NULL,
    INDEX idx_segment_rule (rule_id, segment_no),
    INDEX idx_segment_status (status),
    CONSTRAINT fk_segment_rule FOREIGN KEY (rule_id) REFERENCES rule_doc(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE after_sale (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    after_sale_no VARCHAR(64) NOT NULL,
    order_id BIGINT NOT NULL,
    order_no VARCHAR(64) NOT NULL,
    type VARCHAR(30) NOT NULL,
    refund_amount DECIMAL(12,2) NOT NULL,
    reply_text TEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    created_by BIGINT NOT NULL,
    submitted_by BIGINT NULL,
    submitted_at DATETIME NULL,
    closed_by BIGINT NULL,
    closed_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_after_sale_no UNIQUE (after_sale_no),
    CONSTRAINT uk_after_sale_idempotency UNIQUE (idempotency_key),
    INDEX idx_after_sale_order_status (order_id, status),
    INDEX idx_after_sale_order_no (order_no),
    CONSTRAINT fk_after_sale_order FOREIGN KEY (order_id) REFERENCES order_main(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE after_sale_citation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    after_sale_id BIGINT NOT NULL,
    segment_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    INDEX idx_citation_after_sale (after_sale_id),
    CONSTRAINT fk_citation_after_sale FOREIGN KEY (after_sale_id) REFERENCES after_sale(id),
    CONSTRAINT fk_citation_segment FOREIGN KEY (segment_id) REFERENCES rule_segment(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE agent_session (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    summary_order_no VARCHAR(64) NULL,
    summary_after_sale_types VARCHAR(200) NULL,
    summary_open_questions VARCHAR(1200) NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_session_order_user UNIQUE (order_id, user_id),
    CONSTRAINT fk_session_order FOREIGN KEY (order_id) REFERENCES order_main(id),
    CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE agent_message (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    seq INT NOT NULL,
    role VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_message_session_seq UNIQUE (session_id, seq),
    CONSTRAINT fk_message_session FOREIGN KEY (session_id) REFERENCES agent_session(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE agent_round (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    user_message_id BIGINT NOT NULL,
    retrieved_segment_ids VARCHAR(500) NULL,
    max_score DECIMAL(8,6) NULL,
    answer TEXT NULL,
    status VARCHAR(30) NOT NULL,
    error_message VARCHAR(500) NULL,
    created_at DATETIME NOT NULL,
    INDEX idx_round_session (session_id),
    CONSTRAINT fk_round_session FOREIGN KEY (session_id) REFERENCES agent_session(id),
    CONSTRAINT fk_round_message FOREIGN KEY (user_message_id) REFERENCES agent_message(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE agent_tool_call (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    round_id BIGINT NOT NULL,
    seq INT NOT NULL,
    round_seq INT NOT NULL,
    tool_name VARCHAR(50) NOT NULL,
    input_json MEDIUMTEXT NOT NULL,
    output_json MEDIUMTEXT NOT NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_tool_session_seq UNIQUE (session_id, seq),
    INDEX idx_tool_round (round_id),
    CONSTRAINT fk_tool_session FOREIGN KEY (session_id) REFERENCES agent_session(id),
    CONSTRAINT fk_tool_round FOREIGN KEY (round_id) REFERENCES agent_round(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
