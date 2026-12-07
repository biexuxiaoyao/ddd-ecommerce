CREATE TABLE IF NOT EXISTS tcc_resource (
    id integer PRIMARY KEY CHECK (id = 1),
    available bigint NOT NULL CHECK (available >= 0),
    frozen bigint NOT NULL CHECK (frozen >= 0),
    consumed bigint NOT NULL CHECK (consumed >= 0)
);

CREATE TABLE IF NOT EXISTS tcc_branch (
    transaction_id uuid PRIMARY KEY,
    amount bigint NOT NULL CHECK (amount > 0),
    status varchar(16) NOT NULL CHECK (status IN ('TRIED', 'CONFIRMED', 'CANCELLED'))
);
