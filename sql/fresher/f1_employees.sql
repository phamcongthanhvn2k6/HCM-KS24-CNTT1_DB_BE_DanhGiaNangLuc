-- F1. Lệnh CREATE TABLE employees (xem đề). Chỉ tạo bảng employees, không sửa bảng có sẵn.
CREATE TABLE employees (
    id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    email     VARCHAR(150) NOT NULL,
    role      VARCHAR(20)  NOT NULL,
    room_id   BIGINT,
    salary    BIGINT       NOT NULL,
    hired_at  DATE         NOT NULL DEFAULT CURRENT_DATE,
    CONSTRAINT uq_employees_email UNIQUE (email),
    CONSTRAINT fk_employees_room  FOREIGN KEY (room_id) REFERENCES rooms (id),
    CONSTRAINT ck_employees_role  CHECK (role IN ('CASHIER', 'MANAGER', 'TECHNICIAN')),
    CONSTRAINT ck_employees_salary CHECK (salary >= 4000000)
);
