--liquibase formatted sql

--changeset lop223:013-create-db-version-history-table
CREATE TABLE entity_db_version_history
(
    version_id     BIGSERIAL PRIMARY KEY,
    table_name     VARCHAR(64)  NOT NULL,
    entity_id      BIGINT       NOT NULL,
    version_number INTEGER      NOT NULL,
    operation      VARCHAR(16)  NOT NULL,
    changed_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    changed_by     VARCHAR(100),
    db_user        VARCHAR(100) NOT NULL DEFAULT CURRENT_USER,
    old_data       JSONB,
    new_data       JSONB,
    CONSTRAINT uq_entity_db_version UNIQUE (table_name, entity_id, version_number)
);

CREATE INDEX idx_entity_db_version_lookup
    ON entity_db_version_history (table_name, entity_id, version_number);

--changeset lop223:013-create-db-versioning-function splitStatements:false
CREATE OR REPLACE FUNCTION fn_track_entity_db_version()
    RETURNS TRIGGER
    LANGUAGE plpgsql
AS
$$
DECLARE
v_entity_id    BIGINT;
    v_changed_by   VARCHAR(100);
    v_old_data     JSONB;
    v_new_data     JSONB;
    v_next_version INTEGER;
BEGIN
    IF (TG_OP = 'INSERT') THEN
        v_entity_id := NEW.id;
        v_changed_by := NEW.updated_by;
        v_old_data := NULL;
        v_new_data := to_jsonb(NEW);
    ELSIF (TG_OP = 'UPDATE') THEN
        v_old_data := to_jsonb(OLD);
        v_new_data := to_jsonb(NEW);
        IF (v_old_data IS NOT DISTINCT FROM v_new_data) THEN
            RETURN NEW;
END IF;
        v_entity_id := NEW.id;
        v_changed_by := NEW.updated_by;
    ELSIF (TG_OP = 'DELETE') THEN
        v_entity_id := OLD.id;
        v_changed_by := OLD.updated_by;
        v_old_data := to_jsonb(OLD);
        v_new_data := NULL;
END IF;

    -- Серіалізуємо обчислення номера версії в межах (таблиця, запис)
    PERFORM pg_advisory_xact_lock(hashtext(TG_TABLE_NAME || ':' || v_entity_id::text)::bigint);

SELECT COALESCE(MAX(version_number), 0) + 1
INTO v_next_version
FROM entity_db_version_history
WHERE table_name = TG_TABLE_NAME
  AND entity_id = v_entity_id;

INSERT INTO entity_db_version_history (table_name,
                                       entity_id,
                                       version_number,
                                       operation,
                                       changed_at,
                                       changed_by,
                                       db_user,
                                       old_data,
                                       new_data)
VALUES (TG_TABLE_NAME,
        v_entity_id,
        v_next_version,
        TG_OP,
        CURRENT_TIMESTAMP,
        v_changed_by,
        CURRENT_USER,
        v_old_data,
        v_new_data);

IF (TG_OP = 'DELETE') THEN
        RETURN OLD;
END IF;
RETURN NEW;
END;
$$;

--changeset lop223:013-attach-db-versioning-triggers
CREATE TRIGGER trg_ticket_db_version
    AFTER INSERT OR UPDATE OR DELETE
                    ON ticket
                        FOR EACH ROW
                        EXECUTE FUNCTION fn_track_entity_db_version();

CREATE TRIGGER trg_category_db_version
    AFTER INSERT OR UPDATE OR DELETE
                    ON category
                        FOR EACH ROW
                        EXECUTE FUNCTION fn_track_entity_db_version();

--changeset lop223:013-seed-baseline-db-versions
INSERT INTO entity_db_version_history (table_name, entity_id, version_number, operation, changed_at, changed_by, db_user, old_data, new_data)
SELECT 'category', id, 1, 'BASELINE', CURRENT_TIMESTAMP, updated_by, CURRENT_USER, NULL, to_jsonb(c)
FROM category c;

INSERT INTO entity_db_version_history (table_name, entity_id, version_number, operation, changed_at, changed_by, db_user, old_data, new_data)
SELECT 'ticket', id, 1, 'BASELINE', CURRENT_TIMESTAMP, updated_by, CURRENT_USER, NULL, to_jsonb(t)
FROM ticket t;