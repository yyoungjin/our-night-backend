--  장소 (Venue) 생성
INSERT INTO venues (id, name, address, latitude, longitude, is_partner, created_at, updated_at)
VALUES ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', '서울 페스티벌', '서울시 강남구', 37.5, 127.0, false, NOW(), NOW())
    ON CONFLICT DO NOTHING;

-- 가게 (Store) 생성
INSERT INTO stores (id, name, type, user_id, venue_id, is_active, bank_name, account_number, created_at, updated_at)
VALUES ('cccccccc-cccc-cccc-cccc-cccccccccccc', '부하테스트용 주점', 'FESTIVAL',
        'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
        true, '카카오뱅크', '1234-5678', NOW(), NOW())
    ON CONFLICT DO NOTHING;

-- 메뉴 (StoreMenu) 생성
-- ID: 11111111-1111-1111-1111-111111111111 (치킨)
INSERT INTO store_menus (id, store_id, name, sale_price, status, sequence, is_recommended, is_unlimited, requires_cooking, created_at, updated_at)
VALUES ('11111111-1111-1111-1111-111111111111', 'cccccccc-cccc-cccc-cccc-cccccccccccc',
        '황금올리브치킨', 20000, 'ON_SALE', 1, true, false, true, NOW(), NOW())
    ON CONFLICT DO NOTHING;