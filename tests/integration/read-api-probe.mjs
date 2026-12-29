// Probe the live packaged M03 backend JAR on an isolated internal Docker network.
const BASE = process.env.BACKEND_BASE_URL || "http://backend:8080";
const MODE = process.argv[2] || "live";

async function req(method, path) {
  const res = await fetch(`${BASE}${path}`, {
    method,
    signal: AbortSignal.timeout(10_000),
  });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    json = null;
  }
  return { status: res.status, headers: res.headers, text, json };
}

function assert(cond, message) {
  if (!cond) {
    throw new Error(message);
  }
}

function assertSecurityHeaders(res, label) {
  assert(
    res.headers.get("x-content-type-options") === "nosniff",
    `${label}: missing X-Content-Type-Options: nosniff`,
  );
  assert(
    res.headers.get("x-frame-options") === "DENY",
    `${label}: missing X-Frame-Options: DENY`,
  );
  assert(
    res.headers.get("referrer-policy") === "no-referrer",
    `${label}: missing Referrer-Policy: no-referrer`,
  );
  assert(
    (res.headers.get("cache-control") || "").includes("no-store"),
    `${label}: missing Cache-Control: no-store`,
  );
}

async function waitForHealth() {
  for (let i = 0; i < 60; i++) {
    try {
      const res = await req("GET", "/actuator/health");
      if (res.status === 200 && res.json?.status === "UP") {
        assertSecurityHeaders(res, "/actuator/health");
        return;
      }
    } catch {
      // Backend still starting.
    }
    await new Promise((r) => setTimeout(r, 1000));
  }
  throw new Error("Packaged backend did not become healthy in time");
}

async function runLiveChecks() {
  await waitForHealth();

  // 1. Public config
  const cfg = await req("GET", "/api/v1/public-config");
  assert(cfg.status === 200, `public-config status ${cfg.status}`);
  assertSecurityHeaders(cfg, "public-config");
  assert(cfg.json.facultyKey === "sgu-cntt", "unexpected facultyKey");
  assert(cfg.json.telegramEnabled === false, "telegram must stay disabled in M03");
  assert(cfg.json.telegramChannelUrl === null, "telegramChannelUrl must be null");

  // 2. Sources
  const sources = await req("GET", "/api/v1/sources");
  const faculties = await req("GET", "/api/v1/faculties");
  assert(faculties.status === 200 && Array.isArray(faculties.json) && faculties.json.length === 0, "archive import must not invent faculties");
  assert(sources.status === 200, `sources status ${sources.status}`);
  assertSecurityHeaders(sources, "sources");
  assert(Array.isArray(sources.json) && sources.json.length === 2, "expected 2 imported sources");
  for (const s of sources.json) {
    assert(s.status === "DISABLED", `imported source should default DISABLED, got ${s.status}`);
    assert(Array.isArray(s.warningCodes), "warningCodes must be array");
    assert(!("resumeCursor" in s) && !("raw" in s), "raw/internal field leaked in source");
  }

  // 3. Full keyset pagination over all 48 imported posts
  const seenIds = new Set();
  const ordered = [];
  let cursor = null;
  let pages = 0;
  while (true) {
    const q = cursor
      ? `/api/v1/announcements?limit=15&cursor=${encodeURIComponent(cursor)}`
      : "/api/v1/announcements?limit=15";
    const res = await req("GET", q);
    assert(res.status === 200, `feed page ${pages + 1} status ${res.status}`);
    assertSecurityHeaders(res, `feed page ${pages + 1}`);
    assert(Array.isArray(res.json.items), "items must be array");
    pages++;
    for (const item of res.json.items) {
      assert(!seenIds.has(item.id), `duplicate item ${item.id}`);
      seenIds.add(item.id);
      assert(item.sourceKind === "FACEBOOK_PAGE", "missing/wrong sourceKind");
      assert(!("contentText" in item) && !("contentHash" in item) && !("lastSeenAt" in item), "internal field leaked");
      assert(Array.from(item.excerpt).length <= 280, "excerpt exceeds 280 code points");
      assert(Array.from(item.label).length <= 160, "label exceeds 160 code points");
      ordered.push(item);
    }
    if (res.json.nextCursor === null) break;
    cursor = res.json.nextCursor;
    assert(pages < 10, "pagination loop safety tripped");
  }
  assert(ordered.length === 48, `expected 48 posts across pages, got ${ordered.length}`);
  assert(pages === 4, `expected 4 pages for 48 posts @ limit=15, got ${pages}`);

  for (let i = 1; i < ordered.length; i++) {
    const prev = ordered[i - 1];
    const curr = ordered[i];
    assert(prev.displayTime >= curr.displayTime, "feed not ordered DESC by displayTime");
    if (prev.displayTime === curr.displayTime) {
      assert(prev.id > curr.id, "tie-break id DESC violated");
    }
  }

  // 4. Source filter + cross-source cursor replay rejection
  const srcA = sources.json[0].id;
  const srcB = sources.json[1].id;
  const scopedA = await req("GET", `/api/v1/announcements?limit=5&sourceId=${srcA}`);
  assert(scopedA.status === 200 && scopedA.json.items.length === 5, "scoped feed failed");
  assert(scopedA.json.items.every((i) => i.sourceId === srcA), "source filter leaked other source");
  const replay = await req(
    "GET",
    `/api/v1/announcements?limit=5&sourceId=${srcB}&cursor=${encodeURIComponent(scopedA.json.nextCursor)}`,
  );
  assert(replay.status === 400 && replay.json?.code === "INVALID_CURSOR", "cross-source cursor replay must fail 400");

  // 5. Invalid inputs & method restrictions & locked actuator
  for (const bad of [
    "/api/v1/announcements?limit=0",
    "/api/v1/announcements?limit=101",
    "/api/v1/announcements?sourceId=not-a-uuid",
    "/api/v1/announcements?cursor=forged.token",
  ]) {
    const r = await req("GET", bad);
    assert(r.status === 400, `expected 400 for ${bad}, got ${r.status}`);
    assert((r.headers.get("content-type") || "").startsWith("application/problem+json"), "must return problem+json");
    assertSecurityHeaders(r, bad);
  }
  const postRes = await req("POST", "/api/v1/announcements");
  assert(postRes.status === 405 && postRes.json?.code === "METHOD_NOT_ALLOWED", "POST must return 405");
  for (const act of ["/actuator", "/actuator/env", "/actuator/heapdump"]) {
    const r = await req("GET", act);
    assert(r.status === 404, `actuator ${act} must be 404, got ${r.status}`);
  }

  console.log(
    JSON.stringify({
      mode: "live",
      checks_passed: true,
      sources_count: sources.json.length,
      feed_pages_traversed: pages,
      total_posts_read: ordered.length,
      cross_source_cursor_rejected: true,
      write_method_status: postRes.status,
    }),
  );
}

async function runDbDownChecks() {
  const feed = await req("GET", "/api/v1/announcements?limit=5");
  assert(feed.status === 503, `expected 503 when DB is down, got ${feed.status}: ${feed.text}`);
  assert(
    (feed.headers.get("content-type") || "").startsWith("application/problem+json"),
    "503 must return application/problem+json",
  );
  assertSecurityHeaders(feed, "503 feed");
  assert(feed.json?.code === "STORAGE_UNAVAILABLE", `unexpected 503 code: ${feed.json?.code}`);
  for (const forbidden of ["jdbc:", "postgresql", "SELECT", "Hikari", "m03_smoke", "Exception"]) {
    assert(!feed.text.includes(forbidden), `503 leaked sensitive token: ${forbidden}`);
  }

  const sources = await req("GET", "/api/v1/sources");
  assert(sources.status === 503 && sources.json?.code === "STORAGE_UNAVAILABLE", "sources 503 failed");
  const faculties = await req("GET", "/api/v1/faculties");
  assert(faculties.status === 503 && faculties.json?.code === "STORAGE_UNAVAILABLE", "faculties 503 failed");

  console.log(
    JSON.stringify({
      mode: "db-down",
      checks_passed: true,
      feed_status: feed.status,
      sources_status: sources.status,
      code: feed.json.code,
    }),
  );
}

if (MODE === "live") {
  await runLiveChecks();
} else if (MODE === "db-down") {
  await runDbDownChecks();
} else {
  throw new Error(`Unknown mode: ${MODE}`);
}
