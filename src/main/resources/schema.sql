-- Runs on every startup. Keep it idempotent and use types both MySQL and Postgres accept.
-- Ids are UUID strings generated in the app, so no AUTO_INCREMENT/SERIAL differences.

CREATE TABLE IF NOT EXISTS users (
    id         VARCHAR(36)  PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    email      VARCHAR(150) NOT NULL UNIQUE,
    phone      VARCHAR(20),
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

-- balance can never go negative, even if app code has a bug
CREATE TABLE IF NOT EXISTS accounts (
    id         VARCHAR(36)    PRIMARY KEY,
    user_id    VARCHAR(36)    NOT NULL,
    balance    DECIMAL(19, 2) NOT NULL,
    created_at TIMESTAMP(6)   NOT NULL,
    updated_at TIMESTAMP(6)   NOT NULL,
    CONSTRAINT fk_accounts_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_accounts_balance CHECK (balance >= 0)
);

-- no FK from source/destination to accounts on purpose: MySQL's FK check share-locks both account
-- rows in column order on insert, which breaks our sorted lock order and deadlocks A->B vs B->A.
-- the service checks both accounts exist, and accounts are never deleted.
CREATE TABLE IF NOT EXISTS transactions (
    id                     VARCHAR(36)    PRIMARY KEY,
    type                   VARCHAR(20)    NOT NULL,
    initiated_by           VARCHAR(36)    NOT NULL,
    idempotency_key        VARCHAR(64)    NOT NULL,
    source_account_id      VARCHAR(36),
    destination_account_id VARCHAR(36),
    amount                 DECIMAL(19, 2) NOT NULL,
    status                 VARCHAR(20)    NOT NULL,
    failure_reason         VARCHAR(255),
    created_at             TIMESTAMP(6)   NOT NULL,
    updated_at             TIMESTAMP(6)   NOT NULL,
    -- one transaction per key per user: the real guard when two retries race each other
    CONSTRAINT uq_txn_idempotency UNIQUE (initiated_by, idempotency_key)
);

-- one line per account touched: the debtor gets a DEBIT, the creditor a CREDIT
CREATE TABLE IF NOT EXISTS ledger_entries (
    id             VARCHAR(36)    PRIMARY KEY,
    transaction_id VARCHAR(36)    NOT NULL,
    account_id     VARCHAR(36)    NOT NULL,
    entry_type     VARCHAR(10)    NOT NULL,
    amount         DECIMAL(19, 2) NOT NULL,
    balance_after  DECIMAL(19, 2) NOT NULL,
    created_at     TIMESTAMP(6)   NOT NULL,
    CONSTRAINT fk_ledger_txn FOREIGN KEY (transaction_id) REFERENCES transactions (id),
    CONSTRAINT fk_ledger_account FOREIGN KEY (account_id) REFERENCES accounts (id)
);
