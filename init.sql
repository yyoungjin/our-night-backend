-- 1. Users 테이블 생성
CREATE TABLE IF NOT EXISTS users (
                                     id UUID PRIMARY KEY,
                                     kakao_id BIGINT,
                                     nickname VARCHAR(255),
                                     name VARCHAR(255),
                                     email VARCHAR(255),
                                     role VARCHAR(50),
                                     created_at TIMESTAMP DEFAULT NOW(),
                                     updated_at TIMESTAMP DEFAULT NOW()
);

INSERT INTO users (id, kakao_id, nickname, name, email, role)
VALUES
    ('4edc49c0-3ad2-4699-ba45-6d83068efc66', 123456789, '테스트닉', '테스트유저', 'test@test.com', 'USER')
ON CONFLICT (id) DO NOTHING;


-- 2. Stores 테이블 생성
CREATE TABLE IF NOT EXISTS stores (
                                      id UUID PRIMARY KEY,
                                      user_id UUID NOT NULL,
                                      venue_id UUID,
                                      name VARCHAR(255) NOT NULL,
                                      description TEXT DEFAULT '',
                                      type VARCHAR(50) DEFAULT 'DEFAULT',
                                      bank_name VARCHAR(50) DEFAULT '',
                                      account_number VARCHAR(50) DEFAULT '',
                                      is_active BOOLEAN DEFAULT true,
                                      created_at TIMESTAMP DEFAULT NOW(),
                                      updated_at TIMESTAMP DEFAULT NOW(),
                                      CONSTRAINT fk_user FOREIGN KEY (user_id) REFERENCES users(id)
);

INSERT INTO stores (id, user_id, name, is_active)
VALUES
    ('11111111-1111-1111-1111-111111111111', '4edc49c0-3ad2-4699-ba45-6d83068efc66', '테스트가게', true)
ON CONFLICT (id) DO NOTHING;


-- 3. Store_Menus 테이블 생성
CREATE TABLE IF NOT EXISTS store_menus (
                                           id UUID PRIMARY KEY,
                                           store_id UUID NOT NULL,
                                           name VARCHAR(255) NOT NULL,
                                           sale_price DECIMAL(19, 2) DEFAULT 0,
                                           status VARCHAR(50) DEFAULT 'ON_SALE',
                                           is_recommended BOOLEAN DEFAULT false,
                                           is_unlimited BOOLEAN DEFAULT false,
                                           requires_cooking BOOLEAN DEFAULT false,
                                           sequence INT DEFAULT 0,
                                           created_at TIMESTAMP DEFAULT NOW(),
                                           updated_at TIMESTAMP DEFAULT NOW(),
                                           CONSTRAINT fk_store FOREIGN KEY (store_id) REFERENCES stores(id)
);

INSERT INTO store_menus (id, store_id, name, sale_price, status)
VALUES
    ('22222222-2222-2222-2222-222222222222', '11111111-1111-1111-1111-111111111111', '테스트메뉴', 10000, 'ON_SALE')
ON CONFLICT (id) DO NOTHING;