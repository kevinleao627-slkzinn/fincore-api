CREATE TABLE users (
    id            UUID         PRIMARY KEY,
    name          VARCHAR(120) NOT NULL,
    email         VARCHAR(120) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at    TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE accounts (
    id         UUID          PRIMARY KEY,
    user_id    UUID          NOT NULL,
    balance    NUMERIC(19,2) NOT NULL DEFAULT 0,
    status     VARCHAR(20)   NOT NULL,
    created_at TIMESTAMP(6)  NOT NULL,
    CONSTRAINT fk_accounts_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_accounts_balance_non_negative
        CHECK (balance >= 0)
);

CREATE INDEX idx_accounts_user_id ON accounts (user_id);

CREATE TABLE transactions (
    id                     UUID          PRIMARY KEY,
    source_account_id      UUID          NOT NULL,
    destination_account_id UUID          NOT NULL,
    amount                 NUMERIC(19,2) NOT NULL,
    status                 VARCHAR(20)   NOT NULL,
    created_at             TIMESTAMP(6)  NOT NULL,
    CONSTRAINT fk_transactions_source
        FOREIGN KEY (source_account_id) REFERENCES accounts (id),
    CONSTRAINT fk_transactions_destination
        FOREIGN KEY (destination_account_id) REFERENCES accounts (id),
    CONSTRAINT ck_transactions_amount_positive
        CHECK (amount > 0),
    CONSTRAINT ck_transactions_different_accounts
        CHECK (source_account_id <> destination_account_id)
);

CREATE INDEX idx_transactions_source_created
    ON transactions (source_account_id, created_at DESC);

CREATE INDEX idx_transactions_destination_created
    ON transactions (destination_account_id, created_at DESC);