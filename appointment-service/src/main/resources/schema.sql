CREATE TABLE appointments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  vehicle_id BIGINT NOT NULL,
  customer_name VARCHAR(100) NOT NULL,
  client_type VARCHAR(20) NOT NULL,
  start_at VARCHAR(40) NOT NULL,
  end_at VARCHAR(40) NOT NULL,
  idempotency_key VARCHAR(100)  UNIQUE,
  status VARCHAR(20) NOT NULL
);
