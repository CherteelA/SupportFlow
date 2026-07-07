
CREATE TABLE IF NOT EXISTS tickets (
                                       id BIGSERIAL PRIMARY KEY,
                                       appeal_id INTEGER,
                                       message_id CHARACTER VARYING(255) NOT NULL UNIQUE,
    sender_email CHARACTER VARYING(255) NOT NULL,
    subject CHARACTER VARYING(255) NOT NULL,
    body TEXT,
    status CHARACTER VARYING(20) NOT NULL,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    jira_uri CHARACTER VARYING(1024),
    failed_service CHARACTER VARYING(100)
    );


CREATE TABLE IF NOT EXISTS integration_logs (
                                                id BIGSERIAL PRIMARY KEY,
                                                ticket_id BIGINT NOT NULL REFERENCES tickets(id) ON DELETE CASCADE,
    system_name CHARACTER VARYING(20) NOT NULL,
    status CHARACTER VARYING(20) NOT NULL,
    error_message TEXT,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL
    );


CREATE TABLE IF NOT EXISTS system_settings (
                                               id BIGSERIAL PRIMARY KEY,
                                               setting_key CHARACTER VARYING(100) NOT NULL UNIQUE,
    setting_value TEXT NOT NULL
    );


CREATE INDEX IF NOT EXISTS idx_logs_ticket_id_created_at ON integration_logs (ticket_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_tickets_status ON tickets (status);
CREATE INDEX IF NOT EXISTS idx_tickets_failed_service ON tickets (failed_service);


INSERT INTO system_settings (setting_key, setting_value)
VALUES ('mail_check_interval', '120')
    ON CONFLICT (setting_key) DO NOTHING;