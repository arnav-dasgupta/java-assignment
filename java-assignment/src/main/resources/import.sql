INSERT INTO store(id, name, quantityProductsInStock, version) VALUES (1, 'TONSTAD', 10, 0);
INSERT INTO store(id, name, quantityProductsInStock, version) VALUES (2, 'KALLAX', 5, 0);
INSERT INTO store(id, name, quantityProductsInStock, version) VALUES (3, 'BESTÅ', 3, 0);
ALTER SEQUENCE store_seq RESTART WITH 4;

INSERT INTO product(id, name, stock, version) VALUES (1, 'TONSTAD', 10, 0);
INSERT INTO product(id, name, stock, version) VALUES (2, 'KALLAX', 5, 0);
INSERT INTO product(id, name, stock, version) VALUES (3, 'BESTÅ', 3, 0);
ALTER SEQUENCE product_seq RESTART WITH 4;

INSERT INTO warehouse(id, businessUnitCode, location, capacity, stock, createdAt, archivedAt) 
VALUES (1, 'MWH.001', 'ZWOLLE-001', 100, 10, '2024-07-01', null);
INSERT INTO warehouse(id, businessUnitCode, location, capacity, stock, createdAt, archivedAt)
VALUES (2, 'MWH.012', 'AMSTERDAM-001', 50, 5, '2023-07-01', null);
INSERT INTO warehouse(id, businessUnitCode, location, capacity, stock, createdAt, archivedAt)
VALUES (3, 'MWH.023', 'TILBURG-001', 30, 27, '2021-02-01', null);
ALTER SEQUENCE warehouse_seq RESTART WITH 4;

-- At most one ACTIVE warehouse per business unit code (archived ones keep their code for history).
-- Hibernate annotations can't declare a partial index, so it is created here; in production this
-- would be a migration (e.g. Flyway).
CREATE UNIQUE INDEX warehouse_active_bu_uk ON warehouse (businessUnitCode) WHERE archivedAt IS NULL;
