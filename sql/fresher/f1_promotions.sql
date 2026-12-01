-- F1. Lệnh CREATE TABLE promotions (xem đề). Chỉ tạo bảng promotions, không sửa bảng có sẵn.
CREATE TABLE promotions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    code VARCHAR(20) NOT NULL UNIQUE,
    discount_percentage INT ,
    movie_id BIGINT,
    valid_from DATE DEFAULT CURRENT_DATE NOT NULL,
    valid_to DATE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT fk_movie FOREIGN KEY (movie_id) REFERENCES movies(id) ON DELETE CASCADE,
    CONSTRAINT chk_discount_percentage CHECK (discount_percentage >= 0 AND discount_percentage <= 50),
    CONSTRAINT chk_valid_to CHECK (valid_to > valid_from),
    CONSTRAINT chk_valid_from CHECK (valid_from >= CURRENT_DATE),
    CONSTRAINT chk_code_format CHECK (code REGEXP '^[A-Z0-9]{5,20}$'),
    CONSTRAINT chk_created_at CHECK (created_at <= CURRENT_TIMESTAMP)
);