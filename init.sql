-- init.sql

-- 1. Users 테이블 생성 및 데이터 주입
CREATE TABLE IF NOT EXISTS users (
                                     id UUID PRIMARY KEY,
                                     name VARCHAR(255),
    email VARCHAR(255),
    role VARCHAR(50),
    created_at TIMESTAMP,
    updated_at TIMESTAMP
    );

INSERT INTO users (id, name, email, role, created_at, updated_at)
VALUES
    ('4edc49c0-3ad2-4699-ba45-6d83068efc66', '테스트유저', 'test@test.com', 'USER', NOW(), NOW())
    ON CONFLICT (id) DO NOTHING;


-- 2. Store & Menu 테이블 생성
CREATE TABLE IF NOT EXISTS stores (
                                      id UUID PRIMARY KEY,
                                      name VARCHAR(255),
    is_active BOOLEAN,
    created_at TIMESTAMP,
    updated_at TIMESTAMP
    );

CREATE TABLE IF NOT EXISTS store_menus (
                                           id UUID PRIMARY KEY,
                                           store_id UUID,
                                           name VARCHAR(255),
    sale_price DECIMAL(19, 2),
    status VARCHAR(50),
    created_at TIMESTAMP,
    updated_at TIMESTAMP
    );

-- 테스트용 가게 (ID: gen_random_uuid()를 쓰거나 고정 UUID 사용)
INSERT INTO stores (id, name, is_active, created_at, updated_at)
VALUES
    ('11111111-1111-1111-1111-111111111111', '테스트가게', true, NOW(), NOW())
    ON CONFLICT (id) DO NOTHING;

-- 테스트용 메뉴 (ID: 22222222-2222-2222-2222-222222222222) 
INSERT INTO store_menus (id, store_id, name, sale_price, status, created_at, updated_at)
VALUES
    ('22222222-2222-2222-2222-222222222222', '11111111-1111-1111-1111-111111111111', '테스트메뉴', 10000, 'ON_SALE', NOW(), NOW())
    ON CONFLICT (id) DO NOTHING;