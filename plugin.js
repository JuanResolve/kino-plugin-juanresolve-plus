// JuanResolve Plus — proveedor de la puerta "juanresolve" (PLAN-ULTRA §2 y §4).
// Solo habla con el Worker. No conoce teléfonos, nubes ni apps.
// QuickJS: un solo archivo, sin import, sin fetch/Buffer/process.

const VERSION = "1.0.0";
const API = "https://juanresolve.juandiscordrpc.workers.dev";
const REPO = "JuanResolve/kino-plugin-juanresolve-plus";
const ULTRA_URL = "https://github.com/JuanResolve/kino-plugin-juanresolve-plus/releases/tag/ultra-v1.1.0";
const ULTRA_APK_FALLBACK = "https://github.com/JuanResolve/kino-plugin-juanresolve-plus/releases/download/ultra-v1.1.0/juanresolve-ultra.apk";
let _ultraApkUrl = "";
let _ultraFetchedAt = 0;
async function fetchUltraApkUrl() {
  const now = Date.now();
  if (_ultraApkUrl && now - _ultraFetchedAt < 300000) return _ultraApkUrl;
  try {
    const r = await kino.fetch("https://api.github.com/repos/" + REPO + "/releases", { timeoutMs: 6000 });
    if (r && r.ok) {
      const releases = await r.json();
      if (Array.isArray(releases)) {
        let latest = null;
        for (let i = 0; i < releases.length; i += 1) {
          const tag = String((releases[i] && releases[i].tag_name) || "");
          const m = tag.match(/^ultra-v(.+)$/);
          if (m && (!latest || m[1] > latest.ver)) latest = { ver: m[1], tag: tag };
        }
        if (latest) {
          const r2 = await kino.fetch("https://api.github.com/repos/" + REPO + "/releases/tags/" + latest.tag, { timeoutMs: 6000 });
          if (r2 && r2.ok) {
            const rel = await r2.json();
            if (rel && Array.isArray(rel.assets)) {
              for (let i = 0; i < rel.assets.length; i += 1) {
                const n = String((rel.assets[i] && rel.assets[i].name) || "");
                if (n.slice(-4).toLowerCase() === ".apk") { _ultraApkUrl = rel.assets[i].browser_download_url; _ultraFetchedAt = now; return _ultraApkUrl; }
              }
            }
          }
        }
      }
    }
  } catch (e) { /* ignorar */ }
  if (!_ultraApkUrl) _ultraApkUrl = ULTRA_APK_FALLBACK;
  _ultraFetchedAt = now;
  return _ultraApkUrl;
}
const POLICY_URL = API + "/v1/policy";
const CACHE_KEY = "jp.cache";
const READY_KEY = "jp.ready";
const HELP_KEY = "jp.help";
const TRIAL_DAY = "jp.trial.day";
const TRIAL_N = "jp.trial.n";
const TRIAL_MAX = 50;
const CACHE_MAX = 30;

function note(message) {
  try { kino.log("[plus] " + String(message).slice(0, 200)); } catch (e) { /* sin registro */ }
}

try { kino.log("v" + VERSION + " - JuanResolve Plus"); } catch (e) { /* el kit puede cargar sin kino.log */ }

function configured() {
  try { return kino.storage.get(READY_KEY) === "1"; } catch (e) { return false; }
}

function contribution() {
  try { return kino.storage.get(HELP_KEY) === "1"; } catch (e) { return false; }
}

// --------------------------- Caché local ---------------------------

function cacheRead() {
  try {
    const doc = JSON.parse(kino.storage.get(CACHE_KEY) || "{}");
    return doc && typeof doc === "object" ? doc : {};
  } catch (e) {
    return {};
  }
}

function cacheGet(key) {
  const doc = cacheRead();
  const row = doc[key];
  if (!row || typeof row.url !== "string") return null;
  if (Number(row.exp) && Number(row.exp) < Date.now()) return null;
  return row;
}

function cachePut(key, cloud) {
  const doc = cacheRead();
  const keys = Object.keys(doc);
  if (keys.length >= CACHE_MAX) {
    // Se descarta la entrada más vieja.
    let oldest = keys[0];
    for (let i = 1; i < keys.length; i += 1) {
      if ((Number(doc[keys[i]].at) || 0) < (Number(doc[oldest].at) || 0)) oldest = keys[i];
    }
    delete doc[oldest];
  }
  doc[key] = {
    url: String(cloud.url),
    headers: cloud.headers ? String(cloud.headers) : "",
    exp: Number(cloud.expiresAt) || Date.now() + 2 * 60 * 60 * 1000,
    at: Date.now()
  };
  try { kino.storage.set(CACHE_KEY, JSON.stringify(doc)); } catch (e) { /* sin espacio */ }
}

// --------------------------- Worker ---------------------------

async function askWorker(arg) {
  const r = await kino.fetch(API + "/v1/resolve", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(arg),
    timeoutMs: 4000
  });
  let body = null;
  try { body = r.json; } catch (e) { body = null; }
  if (!body || typeof body !== "object") return null;
  if (body.ok === true && typeof body.url === "string") {
    return { url: body.url, headers: body.headers || "", expiresAt: body.expiresAt };
  }
  if (body.ok === true && body.pending === true) return { pending: true, ref: body.ref || "" };
  return null;
}

// --------------------------- Política (§17) ---------------------------
// La lista de permitidos vive en el Worker, firmada. Aquí solo la clave pública.

const POLICY_KEYS = {
  k2: { kty: "OKP", crv: "Ed25519", x: "dVhw5FpsK823zsHTyG4j8OR-aunUipfkQr4jkaO9XlA" }
};

let policyMemo = null;

async function callerRepo(ctx) {
  try {
    const caller = ctx && ctx.caller;
    if (!caller || !caller.repo) return "";
    return String(caller.repo).replace(/@.*$/, "").toLowerCase();
  } catch (e) {
    return "";
  }
}

function verifyEnvelope(env) {
  try {
    const jwk = POLICY_KEYS[env.kid];
    if (!jwk || !jwk.x || !env.sig || typeof env.policy !== "string") return false;
    const key = kino.crypto.importKey({ format: "jwk", key: jwk });
    return kino.crypto.verify({ key: key, data: env.policy, signature: env.sig }) === true;
  } catch (e) {
    return false;
  }
}

function readSavedPolicy() {
  try {
    const raw = kino.storage.get("jp.policy");
    if (!raw) return null;
    const env = JSON.parse(raw);
    return verifyEnvelope(env) ? env : null;
  } catch (e) {
    return null;
  }
}

async function getPolicy() {
  const now = Math.floor(Date.now() / 1000);
  if (policyMemo && Date.now() - policyMemo.at < 5 * 60 * 1000) return policyMemo.policy;
  const saved = readSavedPolicy();
  const savedPolicy = saved ? (function () { try { return JSON.parse(saved.policy); } catch (e) { return null; } })() : null;
  if (savedPolicy && savedPolicy.exp > now) {
    const at = Number(kino.storage.get("jp.policy.at")) || 0;
    if (at && Date.now() - at < 6 * 60 * 60 * 1000) {
      policyMemo = { at: Date.now(), policy: savedPolicy };
      return savedPolicy;
    }
  }
  try {
    const r = await kino.fetch(POLICY_URL, { timeoutMs: 3000 });
    if (r && r.ok) {
      const env = r.json;
      const p = verifyEnvelope(env) ? JSON.parse(env.policy) : null;
      const newer = p && (!savedPolicy || p.v > savedPolicy.v);
      if (newer && p.exp > now) {
        kino.storage.set("jp.policy", JSON.stringify(env));
        kino.storage.set("jp.policy.at", String(Date.now()));
        policyMemo = { at: Date.now(), policy: p };
        return p;
      }
    }
  } catch (e) { /* sin red: se sigue con la caché */ }
  if (savedPolicy && savedPolicy.exp + 30 * 86400 > now) return savedPolicy;
  return null;
}

function trialAllowed(repo) {
  try {
    const day = new Date().toISOString().slice(0, 10);
    const key = "jp.trial." + (repo || "anon");
    let t = { day: day, n: 0 };
    try { const raw = kino.storage.get(key); if (raw) t = JSON.parse(raw) || t; } catch (e) {}
    if (t.day !== day) t = { day: day, n: 0 };
    if (t.n >= TRIAL_MAX) return false;
    t.n += 1;
    kino.storage.set(key, JSON.stringify(t));
    return true;
  } catch (e) {
    return true;
  }
}

async function allowed(ctx, call) {
  const repo = await callerRepo(ctx);
  const policy = await getPolicy();
  if (!policy) return trialAllowed(repo);
  if ((policy.deny || []).indexOf(repo) >= 0) return false;
  const row = (policy.consumers || []).find(function (x) { return x.repo === repo; });
  return !!(row && (row.calls || []).indexOf(call) >= 0);
}

// --------------------------- Puerta ---------------------------

export async function proto_juanresolve_resolve(arg, ctx) {
  if (!(await allowed(ctx, "resolve"))) throw new Error("denied");
  const a = arg && typeof arg === "object" ? arg : {};
  const ref = String(a.ref || "").slice(0, 400);
  if (!ref) throw new Error("bad_input");
  const lang = String(a.lang || "").slice(0, 16);
  const key = ref + "|" + lang;

  const saved = cacheGet(key);
  if (saved) return { source: "plus", url: saved.url, headers: saved.headers || "" };

  let cloud = null;
  try {
    cloud = await askWorker({
      ref: ref,
      lang: lang,
      title: a.title ? String(a.title).slice(0, 160) : undefined,
      year: Number(a.year) || undefined,
      isTv: a.isTv === true,
      season: Number(a.season) || undefined,
      episode: Number(a.episode) || undefined
    });
  } catch (e) {
    note("worker " + (e && e.code ? e.code : "unavailable"));
    cloud = null;
  }

  if (cloud && cloud.url) {
    cachePut(key, cloud);
    note("resolve ok url");
    return { source: "plus", url: cloud.url, headers: cloud.headers || "" };
  }

  // Sin URL en la nube: hand-off. Kino lo entrega a la app de Ultra.
  const token = cloud && cloud.pending && cloud.ref ? cloud.ref : ref;
  note("resolve handoff");
  return { source: "plus", protocol: "juanresolveultra", ref: token };
}

export async function proto_juanresolve_status() {
  return {
    configured: configured(),
    contributor: contribution(),
    mode: configured() ? "plus-ultra" : "standard"
  };
}

// --------------------------- Setup (apiVersion 30) ---------------------------

export async function setupStatus() {
  return { ready: configured(), label: configured() ? "Listo" : "Sin configurar" };
}

export async function setupRun(arg) {
  const step = Number(arg && arg.step) || 0;
  if (step > 0) return { done: true, progress: 1, label: "Listo" };
  try { kino.storage.set(READY_KEY, "1"); } catch (e) { /* sin espacio */ }
  note("setup ready");
  return { done: true, progress: 1, label: "Listo" };
}

// --------------------------- Pantalla ---------------------------

export async function screen() {
  const ultraUrl = await fetchUltraApkUrl();
  const on = contribution();
  const kids = [
    { type: "Text", key: "jp_title", text: "JuanResolve Plus", style: "h1", textAlign: "center" },
    {
      type: "Text", key: "jp_lead",
      text: "Conecta los plugins de JuanResolve con la red de contribución.",
      textEn: "Connects JuanResolve plugins to the contribution network.",
      textAlign: "center", color: "secondary"
    },
    {
      type: "Text", key: "jp_state",
      text: configured() ? "Conectado" : "Sin configurar",
      textEn: configured() ? "Connected" : "Not configured",
      textAlign: "center", color: configured() ? "secondary" : "error"
    },
    {
      type: "Text", key: "jp_help_title", text: "Ayudar a la comunidad", style: "h5"
    },
    {
      type: "Text", key: "jp_help_note",
      text: "Solo se envían enlaces y datos técnicos del stream. Nunca tu historial.",
      textEn: "Only links and technical stream data are sent. Never your history.",
      color: "muted"
    },
    {
      type: "Switch", key: "jp_help", labelText: "Ayudar a la comunidad",
      labelEn: "Help the community", value: on, onChanged: { event: "jp_toggle" }
    },
    {
      type: "Button", variant: "secondary", key: "jp_test",
      labelText: "Probar conexión", labelEn: "Test connection",
      onPressed: { event: "jp_test" }
    },
    {
      type: "Button", variant: "secondary", key: "jp_ultra",
      labelText: "Instalar Ultra", labelEn: "Install Ultra",
      onPressed: { go: { url: { href: ultraUrl } } }
    }
  ];
  return {
    type: "Scaffold", key: "jp_screen",
    appBar: {
      type: "AppBar", key: "jp_appbar", mergeWithKinoBar: true, dense: true,
      leading: { type: "IconButton", key: "jp_close", icon: "close", labelText: "Cerrar", labelTextEn: "Close", onPressed: { close: true } },
      title: "JuanResolve Plus", titleEn: "JuanResolve Plus"
    },
    body: {
      type: "Column", key: "jp_body", padding: { compact: 24, expanded: 48 }, gap: 16,
      crossAxisAlignment: "center", children: kids
    }
  };
}

export async function screenEvent(ev) {
  const name = ev && ev.name ? String(ev.name) : "";
  const s = (ev && ev.state) || {};
  let value = ev && ev.value !== undefined ? ev.value : ev && ev.arg;

  if (name === "jp_toggle") {
    const on = value === true || value === "true" || (value && value.value === true);
    try { kino.storage.set(HELP_KEY, on ? "1" : "0"); } catch (e) { /* sin espacio */ }
    return { state: Object.assign({}, s, { help: on }) };
  }

  if (name === "jp_test") {
    try {
      const r = await kino.fetch(API + "/v1/health", { timeoutMs: 4000 });
      const ok = r.ok === true;
      return { toast: ok ? "Conexión correcta" : "Sin conexión", toastEn: ok ? "Connection ok" : "No connection" };
    } catch (e) {
      return { toast: "Sin conexión", toastEn: "No connection" };
    }
  }

  return { state: {} };
}
