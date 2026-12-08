CREATE OR REPLACE FUNCTION reject_audit_log_mutation()
    RETURNS TRIGGER AS
$$
BEGIN
    IF TG_OP = 'UPDATE'
        AND OLD.customer_id IS NOT NULL
        AND NEW.customer_id IS NULL
        AND (to_jsonb(NEW) - 'customer_id') = (to_jsonb(OLD) - 'customer_id') THEN
        RETURN NEW;
    END IF;
 
    RAISE EXCEPTION 'auth_audit_logs is append-only: % is not permitted', TG_OP;
END;
$$ LANGUAGE plpgsql;