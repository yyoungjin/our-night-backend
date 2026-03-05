import http from 'k6/http';
import { check, sleep } from 'k6';
import { randomIntBetween } from 'https://jslib.k6.io/k6-utils/1.2.0/index.js';
import { uuidv4 } from 'https://jslib.k6.io/k6-utils/1.4.0/index.js';

// 설정: 3000 테이블 상황 시뮬레이션
export const options = {
    scenarios: {
        peak_load: {
            executor: 'ramping-vus',
            startVUs: 0,
            stages: [
                { duration: '30s', target: 100 },  // 웜업 (커넥션 풀이 서서히 참)
                { duration: '1m', target: 3000 },  // 3000명 동시 접속 (각 테이블당 1명씩만 눌러도 3000)
                { duration: '30s', target: 0 },    // 종료
            ],
            gracefulRampDown: '30s',
        },
    },
    thresholds: {
        http_req_duration: ['p(95)<500'], // 95% 요청이 500ms 안에 끝나야 함 (실패할 것임)
        http_req_failed: ['rate<0.01'],   // 에러율 1% 미만 (실패할 것임)
    },
};

// 테스트에 사용할 더미 데이터 (실제 DB에 존재하는 ID로 교체 필요)
const VALID_MENU_ID = '22222222-2222-2222-2222-222222222222';

export default function () {
    // 1. 가상 유저 데이터 생성
    const tableId = uuidv4(); // 매번 새로운 테이블 ID (또는 미리 정의된 3000개 중 하나)
    const userId = uuidv4();
    const requestId = uuidv4(); // 멱등성 키
    const TOKEN = 'Bearer REDACTED_JWT';

    // 2. 요청 페이로드 구성
    const payload = JSON.stringify({
        tableId: tableId,
        menuId: VALID_MENU_ID,
        quantity: randomIntBetween(1, 5),
        userId: userId,
        requestId: requestId
    });

    const params = {
        headers: {
            'Content-Type': 'application/json',
            'Authorization': TOKEN,
            'Idempotency-Key': requestId,
            'X-User-Id': userId
        },
        tags: {
            name: 'AddItemToCart',
        },
    };

    // 3. API 호출 (장바구니 담기)
    const res = http.post('http://localhost:8080/api/customer/carts/items', payload, params);

    if (res.status !== 200) {
        console.error(`❌ Error Status: ${res.status}`);
        console.error(`❌ Error Body: ${res.body}`);
    }

    // 4. 검증
    check(res, {
        'status is 200': (r) => r.status === 200,
        'error is connection timeout': (r) => r.status === 500 || r.status === 503, // 타임아웃 발생 확인용
    });

    // 유저 행동 패턴: 주문 후 잠시 대기 (1초 ~ 5초)
    sleep(randomIntBetween(1, 5));
}