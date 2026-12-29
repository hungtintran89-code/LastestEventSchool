-- Synthetic, test-only PostgreSQL transaction rollback probe.
CREATE TABLE m02_should_rollback (id integer PRIMARY KEY);
SELECT * FROM m02_intentionally_nonexistent_table;
