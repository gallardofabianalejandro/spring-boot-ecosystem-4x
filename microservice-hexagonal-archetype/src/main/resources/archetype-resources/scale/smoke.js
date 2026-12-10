// Carga minima contra el balanceador. Reemplazar por el recorrido real del servicio.
import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8088';
const PATH = __ENV.LOAD_PATH || '/actuator/health/readiness';

export const options = {
  setupTimeout: '3m',
  vus: Number(__ENV.VUS || 20),
  duration: __ENV.DURATION || '60s',
  // Solo la carga: los sondeos de setup() fallan mientras la API arranca.
  thresholds: { 'http_req_failed{scenario:default}': ['rate<0.01'], checks: ['rate>0.99'] },
};

export function setup() {
  for (let i = 0; i < 90; i++) {
    if (http.get(`${BASE}/actuator/health`).status === 200) return;
    sleep(2);
  }
  throw new Error('la API no respondio');
}

export default function () {
  check(http.get(`${BASE}${PATH}`), { 'responde 200': (r) => r.status === 200 });
}
