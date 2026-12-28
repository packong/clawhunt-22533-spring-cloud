CREATE TABLE handovers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  appointment_id BIGINT UNIQUE,
  vehicle_id BIGINT,
  checkout_mileage BIGINT, checkout_fuel DOUBLE,
  return_mileage BIGINT, return_fuel DOUBLE,
  status VARCHAR(20)
);
