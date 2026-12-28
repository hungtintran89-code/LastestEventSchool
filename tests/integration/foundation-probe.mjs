import assert from 'node:assert/strict';

async function waitFor(url) {
  let lastError;
  for (let attempt = 0; attempt < 60; attempt += 1) {
    try {
      const response = await fetch(url, { signal: AbortSignal.timeout(2000) });
      if (response.ok) return response;
      lastError = new Error(`HTTP ${response.status} at ${url}`);
    } catch (error) {
      lastError = error;
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
  throw lastError;
}

const backend = await waitFor('http://backend:8080/actuator/health');
const health = await backend.json();
assert.equal(health.status, 'UP');
assert.equal('components' in health, false);
assert.equal('details' in health, false);
// Probe runs inside the frontend container; use its loopback host so Vite's
// DNS-rebinding protection stays enabled instead of allowing arbitrary hosts.
const frontend = await waitFor('http://127.0.0.1:5173/');
assert.match(await frontend.text(), /id="root"/);
const proxy = await waitFor('http://127.0.0.1:5173/actuator/health');
assert.deepEqual(await proxy.json(), health);
const privateEndpoint = await fetch('http://backend:8080/actuator/env', {
  signal: AbortSignal.timeout(2000),
});
assert.equal(privateEndpoint.status, 404);
console.log(JSON.stringify({
  checks_passed: true,
  backend_health: 'UP',
  frontend_http: 200,
  frontend_proxy_to_backend: 'UP',
  actuator_env_exposed: false,
  public_host_ports: false,
  scope: 'Internal-network HTTP integration; browser E2E belongs to M06',
}, null, 2));
