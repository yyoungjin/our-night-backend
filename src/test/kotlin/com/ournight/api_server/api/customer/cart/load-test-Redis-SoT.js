import http from 'k6/http';
import { check, sleep } from 'k6';
import { randomIntBetween } from 'https://jslib.k6.io/k6-utils/1.2.0/index.js';
import { uuidv4 } from 'https://jslib.k6.io/k6-utils/1.4.0/index.js';

// 1. 테스트 설정 (Virtual Users, Duration)
export const options = {
    stages: [
        { duration: '10s', target: 100 },  // 10초 동안 100명까지 서서히 증가 (Warm-up)
        { duration: '30s', target: 1000 }, // 30초 동안 1,000명까지 증가 (Load)
        { duration: '20s', target: 5000 }, // 20초 동안 5,000명까지 폭발적 증가 (Stress)
        { duration: '10s', target: 0 },    // 10초 동안 종료 (Cool-down)
    ],
    thresholds: {
        http_req_duration: ['p(95)<200'], // 95%의 요청이 200ms 안에 끝나야 성공
        http_req_failed: ['rate<0.01'],   // 에러율은 1% 미만이어야 함
    },
};

// 2. 테스트에 사용할 상수 (서버 환경에 맞게 변경하세요)
const BASE_URL = 'http://localhost:8080/api/customer/carts';
const STORE_ID = '11111111-1111-1111-1111-111111111111';
const MENU_IDS = [
    '11111111-1111-1122-1232-525324242423',
    '22222222-2222-2222-2222-222222222222',
    '11111111-1212-3123-3234-213535242343'
];

export default function () {
    // 가상의 사용자(VU)마다 고유한 Table ID 생성
    // (실제로는 로그인 토큰 등이 필요하겠지만 여기선 TableId로 식별한다고 가정)
    const tableId = uuidv4();
    const menuId = MENU_IDS[randomIntBetween(0, MENU_IDS.length - 1)];
    const userId = uuidv4();

    // --- 시나리오: 장바구니 담기 (POST) ---
    const payload = JSON.stringify({
        tableId: tableId,
        menuId: menuId,
        storeId: STORE_ID,
        quantity: randomIntBetween(1, 5), // 1~5개 랜덤
    });

    const params = {
        headers: {
            'Content-Type': 'application/json',
            'Idempotency-Key': uuidv4(), // 요청마다 고유한 키 (따닥 방지 테스트용)
            'X-Timestamp': Date.now(),   // 현재 시간 (Lua Script Guard 통과용)
            'X-User-Id': userId
        },
    };

    const res = http.post(`${BASE_URL}/items`, payload, params);

    // 검증
    check(res, {
        'status is 200': (r) => r.status === 200,
    });

    // --- 시나리오: 짧은 대기 (Real-world simulation) ---
    sleep(1);
}