// Goat Store file server (Cloudflare Worker).
// Keeps APKs in a private GitHub repo: the store uploads and downloads through here,
// and the GitHub key never leaves Cloudflare.
//
// Secret needed: GITHUB_TOKEN (fine-grained, one repo, Contents: read and write).

const REPO = "liilsev/goat-store-apks";
const PROJECT = "coated-tv";
const TAG = "apks";
const MAX_BYTES = 100 * 1000 * 1000; // Cloudflare free plan request limit
const DOCS = `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents`;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    try {
      if (request.method === "POST" && url.pathname === "/upload") return await upload(request, url, env);
      const file = url.pathname.match(/^\/d\/(\d+)\/[A-Za-z0-9._-]+\.apk$/);
      if (request.method === "GET" && file) return await download(request, url, env, file[1]);
      return new Response("Goat Store files", { status: url.pathname === "/" ? 200 : 404 });
    } catch (error) {
      console.log(error.stack || error);
      return new Response(error.status ? error.message : "Server error", { status: error.status || 500 });
    }
  },
};

function fail(status, message) {
  return Object.assign(new Error(message), { status });
}

// Who is asking. Firestore itself checks the sign-in token: a fake one is refused there.
function signedIn(request) {
  const token = (request.headers.get("Authorization") || "").replace(/^Bearer /, "");
  if (!token) return null;
  try {
    const part = token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
    const uid = JSON.parse(atob(part)).user_id;
    return /^[A-Za-z0-9]{1,128}$/.test(uid) ? { uid, token } : null;
  } catch {
    return null;
  }
}

async function readDoc(user, path) {
  const res = await fetch(`${DOCS}/${path}`, { headers: { Authorization: `Bearer ${user.token}` } });
  if (res.status === 404) return null;
  if (!res.ok) throw fail(401, "Sign in again.");
  return (await res.json()).fields || {};
}

const isAdmin = async (user) => (await readDoc(user, `admins/${user.uid}`)) !== null;

async function mayUpload(user) {
  if (await isAdmin(user)) return true;
  const profile = await readDoc(user, `store_users/${user.uid}`);
  if (profile?.accountStatus?.stringValue === "SUSPENDED") return false;
  const publisher = await readDoc(user, `publishers/${user.uid}`);
  return publisher?.status?.stringValue === "APPROVED";
}

// True when a live store app points at this file.
async function isPublished(fileUrl) {
  const equals = (field, value) => ({
    fieldFilter: { field: { fieldPath: field }, op: "EQUAL", value: { stringValue: value } },
  });
  const res = await fetch(`${DOCS}:runQuery`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "apps" }],
        where: { compositeFilter: { op: "AND", filters: [equals("visibility", "STORE"), equals("apkUrl", fileUrl)] } },
        limit: 1,
      },
    }),
  });
  if (!res.ok) throw fail(502, "Could not check the app list.");
  return (await res.json()).some((row) => row.document);
}

function github(env, url, options = {}) {
  return fetch(url, {
    ...options,
    headers: {
      Authorization: `Bearer ${env.GITHUB_TOKEN}`,
      Accept: "application/vnd.github+json",
      "User-Agent": "goat-store-files",
      ...options.headers,
    },
  });
}

async function releaseId(env) {
  const api = `https://api.github.com/repos/${REPO}/releases`;
  let res = await github(env, `${api}/tags/${TAG}`);
  if (res.status === 404) {
    res = await github(env, api, { method: "POST", body: JSON.stringify({ tag_name: TAG, name: "Store APKs" }) });
  }
  if (!res.ok) throw fail(502, `GitHub refused (${res.status}). Check the repo and the key.`);
  return (await res.json()).id;
}

async function upload(request, url, env) {
  const user = signedIn(request);
  if (!user) throw fail(401, "Sign in first.");
  if (!(await mayUpload(user))) throw fail(403, "Only approved publishers can upload.");
  const length = Number(request.headers.get("Content-Length"));
  if (!length || !request.body) throw fail(411, "Empty file.");
  if (length > MAX_BYTES) throw fail(413, "The APK is over 100 MB.");

  const label = (url.searchParams.get("app") || "app").replace(/[^A-Za-z0-9._-]/g, "_").slice(0, 80);
  const name = `${label}-${crypto.randomUUID()}.apk`;
  const release = await releaseId(env);
  const pipe = new FixedLengthStream(length);
  const sending = request.body.pipeTo(pipe.writable);
  const res = await github(env, `https://uploads.github.com/repos/${REPO}/releases/${release}/assets?name=${name}`, {
    method: "POST",
    headers: { "Content-Type": "application/vnd.android.package-archive" },
    body: pipe.readable,
    duplex: "half",
  });
  if (!res.ok) throw fail(502, `GitHub upload failed (${res.status}).`);
  await sending;
  const asset = await res.json();
  return Response.json({ url: `${url.origin}/d/${asset.id}/${name}` });
}

async function download(request, url, env, assetId) {
  const user = signedIn(request);
  const allowed = (user && (await isAdmin(user))) || (await isPublished(url.origin + url.pathname));
  if (!allowed) throw fail(403, "This app is not available.");

  // GitHub answers with a short-lived private link; we fetch it here so nobody sees it.
  const asset = await github(env, `https://api.github.com/repos/${REPO}/releases/assets/${assetId}`, {
    headers: { Accept: "application/octet-stream" },
    redirect: "manual",
  });
  const location = asset.headers.get("Location");
  const file = location ? await fetch(location) : asset;
  if (!file.ok) throw fail(404, "File not found.");
  const headers = { "Content-Type": "application/vnd.android.package-archive" };
  const length = file.headers.get("Content-Length");
  if (length) headers["Content-Length"] = length;
  return new Response(file.body, { headers });
}
