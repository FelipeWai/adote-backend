ALTER TABLE tokens_usuario
    ADD CONSTRAINT uq_tokens_usuario_token_hash UNIQUE (token_hash);
