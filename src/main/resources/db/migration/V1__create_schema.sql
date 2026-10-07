-- Esquema inicial. Reproduce el que Hibernate generaba con ddl-auto=update y añade lo que faltaba:
-- claves foráneas e índices. Es idempotente (IF NOT EXISTS) para poder aplicarse sobre una base creada antes
-- con Hibernate; en ese caso las tablas se conservan y solo se crean los índices que falten.
-- Regla de Flyway: una migración ya aplicada no se edita; los cambios nuevos van en V2, V3...

CREATE TABLE IF NOT EXISTS products (
    id            integer,
    minimum_stock integer       NOT NULL,
    name          varchar(255)  NOT NULL,
    price         numeric(12,2) NOT NULL,
    stock         integer       NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS restock_orders (
    id         integer,
    created_at timestamp    NOT NULL,
    status     varchar(255) NOT NULL CHECK (status IN ('CREATED', 'PROCESSING', 'COMPLETED', 'CANCELLED')),
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS restock_order_items (
    id         integer,
    product_id bigint  NOT NULL,
    quantity   integer NOT NULL,
    order_id   bigint,
    PRIMARY KEY (id),
    FOREIGN KEY (product_id) REFERENCES products (id),
    FOREIGN KEY (order_id)   REFERENCES restock_orders (id)
);

CREATE TABLE IF NOT EXISTS sales (
    id         integer,
    sale_date  date          NOT NULL,
    product_id bigint        NOT NULL,
    quantity   integer       NOT NULL,
    total      numeric(12,2) NOT NULL,
    PRIMARY KEY (id),
    FOREIGN KEY (product_id) REFERENCES products (id)
);

-- El resumen de ventas filtra por día; los ítems se cargan por orden.
CREATE INDEX IF NOT EXISTS idx_sales_sale_date ON sales (sale_date);
CREATE INDEX IF NOT EXISTS idx_restock_order_items_order_id ON restock_order_items (order_id);
CREATE INDEX IF NOT EXISTS idx_sales_product_id ON sales (product_id);
