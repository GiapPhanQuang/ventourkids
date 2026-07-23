-- FK ai_message.conversation_id → ai_conversation.id (ON DELETE CASCADE).
-- Safe to re-run. Includes orphan cleanup before adding constraints.

DO $$
BEGIN
    -- Remove orphan ai_message rows that reference missing conversations.
    DELETE FROM ai_message m
    WHERE NOT EXISTS (
        SELECT 1
        FROM ai_conversation c
        WHERE c.id = m.conversation_id
    );

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_ai_message_conversation'
    ) THEN
        ALTER TABLE ai_message
            ADD CONSTRAINT fk_ai_message_conversation
            FOREIGN KEY (conversation_id)
            REFERENCES ai_conversation(id)
            ON DELETE CASCADE;
    END IF;
END $$;

-- Optional: FK ai_conversation.account_id → accounts.id (ON DELETE SET NULL).
DO $$
BEGIN
    -- Null out orphan account references before adding FK.
    UPDATE ai_conversation c
    SET account_id = NULL
    WHERE c.account_id IS NOT NULL
      AND NOT EXISTS (
          SELECT 1
          FROM accounts a
          WHERE a.id = c.account_id
      );

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_ai_conversation_account'
    ) THEN
        ALTER TABLE ai_conversation
            ADD CONSTRAINT fk_ai_conversation_account
            FOREIGN KEY (account_id)
            REFERENCES accounts(id)
            ON DELETE SET NULL;
    END IF;
END $$;
