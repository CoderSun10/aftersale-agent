ALTER TABLE agent_session
    ADD COLUMN compressed_up_to_seq INT NOT NULL DEFAULT 0 AFTER summary_open_questions;

UPDATE agent_session s
JOIN (
    SELECT session_id, GREATEST(COUNT(*) - 7, 0) AS boundary_seq
    FROM agent_message
    GROUP BY session_id
) m ON m.session_id = s.id
SET s.compressed_up_to_seq = m.boundary_seq
WHERE s.summary_order_no IS NOT NULL
   OR s.summary_after_sale_types IS NOT NULL
   OR s.summary_open_questions IS NOT NULL;
