-- Pay in 4: merchants, checkout sessions, requests, decisions, plans, installments,
-- limits and payment methods. Renumber to your next free Flyway version.

CREATE TABLE merchants
(
    id              UUID PRIMARY KEY     DEFAULT uuidv7(),
    name            TEXT        NOT NULL,
    -- SHA-256 of the merchant's secret key; the key itself is never stored.
    api_key_hash    TEXT        NOT NULL UNIQUE,
    -- Success and cancel URLs of a checkout must start with this origin.
    redirect_origin TEXT        NOT NULL,
    status          TEXT        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE payment_methods
(
    id              UUID PRIMARY KEY     DEFAULT uuidv7(),
    customer_id     UUID        NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
    brand           TEXT        NOT NULL,
    last4           CHAR(4)     NOT NULL,
    exp_month       SMALLINT    NOT NULL CHECK (exp_month BETWEEN 1 AND 12),
    exp_year        SMALLINT    NOT NULL,
    -- Token from the payment processor. Never store card numbers.
    processor_token TEXT        NOT NULL,
    status          TEXT        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'REMOVED')),
    is_default      BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_payment_methods_customer ON payment_methods (customer_id) WHERE status = 'ACTIVE';

CREATE TABLE checkout_sessions
(
    id              UUID PRIMARY KEY     DEFAULT uuidv7(),
    merchant_id     UUID        NOT NULL REFERENCES merchants (id),
    -- SHA-256 of the random token in the checkout URL.
    token_hash      TEXT        NOT NULL UNIQUE,
    order_reference TEXT        NOT NULL,
    amount_cents    BIGINT      NOT NULL CHECK (amount_cents > 0),
    currency        CHAR(3)     NOT NULL DEFAULT 'USD' CHECK (currency = 'USD'),
    description     TEXT        NOT NULL,
    items           TEXT        NOT NULL, -- JSON array, written and read by the application
    success_url     TEXT        NOT NULL,
    cancel_url      TEXT        NOT NULL,
    status          TEXT        NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'PENDING_REVIEW', 'COMPLETED', 'DECLINED', 'CANCELLED', 'EXPIRED')),
    customer_id     UUID        REFERENCES customers (id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at      TIMESTAMPTZ NOT NULL,
    completed_at    TIMESTAMPTZ
);
CREATE INDEX idx_checkout_sessions_merchant_order ON checkout_sessions (merchant_id, order_reference);

CREATE TABLE loan_requests
(
    id                  UUID PRIMARY KEY     DEFAULT uuidv7(),
    -- RESTRICT: a customer with loan records cannot be deleted (retention).
    customer_id         UUID        NOT NULL REFERENCES customers (id) ON DELETE RESTRICT,
    checkout_session_id UUID        NOT NULL REFERENCES checkout_sessions (id),
    payment_method_id   UUID        NOT NULL REFERENCES payment_methods (id),
    amount_cents        BIGINT      NOT NULL CHECK (amount_cents > 0),
    first_payment_cents BIGINT      NOT NULL CHECK (first_payment_cents > 0),
    schedule_start_date DATE        NOT NULL,
    description         TEXT        NOT NULL,
    status              TEXT        NOT NULL CHECK (status IN
                                                    ('SUBMITTED', 'APPROVED', 'ACCEPTED', 'FAILED_PAYMENT', 'DECLINED',
                                                     'PENDING_REVIEW', 'EXPIRED')),
    idempotency_key     TEXT        NOT NULL,
    decided_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- Same key from the same customer is the same submission.
CREATE UNIQUE INDEX uq_loan_requests_customer_idempotency ON loan_requests (customer_id, idempotency_key);
-- At most one live request per checkout; a FAILED_PAYMENT one can be retried.
CREATE UNIQUE INDEX uq_loan_requests_live_per_checkout ON loan_requests (checkout_session_id)
    WHERE status IN ('SUBMITTED', 'APPROVED', 'ACCEPTED', 'PENDING_REVIEW');
CREATE INDEX idx_loan_requests_status_created ON loan_requests (status, created_at);
CREATE INDEX idx_loan_requests_customer_created ON loan_requests (customer_id, created_at);

CREATE TABLE loan_decisions
(
    id               UUID PRIMARY KEY     DEFAULT uuidv7(),
    loan_request_id  UUID        NOT NULL REFERENCES loan_requests (id),
    outcome          TEXT        NOT NULL CHECK (outcome IN ('APPROVED', 'DECLINED', 'PENDING_REVIEW')),
    rule_set_version TEXT        NOT NULL,
    reason_codes     TEXT        NOT NULL,
    inputs           TEXT        NOT NULL, -- JSON snapshot of what the rules saw
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_loan_decisions_request ON loan_decisions (loan_request_id);

-- Decisions are evidence: no edits, no deletes. A new decision is a new row.
CREATE OR REPLACE FUNCTION reject_loan_decision_mutation() RETURNS TRIGGER AS
$$
BEGIN
    RAISE EXCEPTION 'loan_decisions is append-only: % is not permitted', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_loan_decisions_immutable
    BEFORE UPDATE OR DELETE
    ON loan_decisions
    FOR EACH ROW
EXECUTE FUNCTION reject_loan_decision_mutation();

CREATE TABLE loan_plans
(
    id              UUID PRIMARY KEY     DEFAULT uuidv7(),
    loan_request_id UUID        NOT NULL UNIQUE REFERENCES loan_requests (id),
    customer_id     UUID        NOT NULL REFERENCES customers (id) ON DELETE RESTRICT,
    total_cents     BIGINT      NOT NULL CHECK (total_cents > 0),
    status          TEXT        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'PAID', 'CANCELLED')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_loan_plans_customer_status ON loan_plans (customer_id, status);

CREATE TABLE loan_installments
(
    id                 UUID PRIMARY KEY     DEFAULT uuidv7(),
    plan_id            UUID        NOT NULL REFERENCES loan_plans (id),
    installment_number SMALLINT    NOT NULL CHECK (installment_number BETWEEN 1 AND 4),
    due_date           DATE        NOT NULL,
    amount_cents       BIGINT      NOT NULL CHECK (amount_cents > 0),
    status             TEXT        NOT NULL DEFAULT 'SCHEDULED' CHECK (status IN ('SCHEDULED', 'PAID', 'FAILED')),
    paid_at            TIMESTAMPTZ,
    UNIQUE (plan_id, installment_number)
);
CREATE INDEX idx_loan_installments_due ON loan_installments (due_date) WHERE status = 'SCHEDULED';

-- One row per customer. Created on first use with the default limit; the row is
-- locked (SELECT ... FOR UPDATE) while a request is decided so two requests
-- cannot both spend the same limit.
CREATE TABLE customer_credit_limits
(
    customer_id UUID PRIMARY KEY REFERENCES customers (id) ON DELETE CASCADE,
    limit_cents BIGINT      NOT NULL CHECK (limit_cents >= 0),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Two new consent types for Pay in 4. The list is every type used so far.
ALTER TABLE consent_records DROP CONSTRAINT IF EXISTS consent_records_consent_type_check;
ALTER TABLE consent_records
    ADD CONSTRAINT consent_records_consent_type_check
        CHECK (consent_type IN ('TERMS_OF_SERVICE', 'PRIVACY_POLICY', 'ESIGN_CONSENT', 'MARKETING_OPT_IN',
                                'CIP_NOTICE_ACKNOWLEDGED', 'KYC_CERTIFICATION',
                                'PLAN_TERMS', 'RECURRING_PAYMENT_AUTHORIZATION'));
