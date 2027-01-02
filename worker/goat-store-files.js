// Goat Store file server (Cloudflare Worker).
// It also keeps Goat Community's photos, videos and voice notes. Those arrive already
// encrypted by the app, which keeps the keys; this server never sees what is in them.
// Keeps APKs in a private GitHub repo: the store uploads and downloads through here,
// and the GitHub key never leaves Cloudflare.
//
// Secret needed: GITHUB_TOKEN (fine-grained, one repo, Contents: read and write).

const REPO = "liilsev/goat-store-apks";
const PROJECT = "coated-tv";
const TAG = "apks";
// Cloudflare's free plan takes 100 MB per request, so the store sends big APKs in parts.
const MAX_BYTES = 100 * 1000 * 1000;
// 2 GB in all. Also keeps one download within the free plan's 50 requests to GitHub.
const MAX_PARTS = 20;
// One encrypted Community file: 90 MB of media plus the encryption overhead.
const MAX_MEDIA_BYTES = 95 * 1000 * 1000;
const DOCS = `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents`;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    try {
      if (request.method === "POST" && url.pathname === "/upload") return await upload(request, url, env);
      const file = url.pathname.match(/^\/d\/(\d+(?:-\d+)*)\/[A-Za-z0-9._-]+\.apk$/);
      if (request.method === "GET" && file) return await download(request, url, env, file[1].split("-"));
      if (request.method === "POST" && url.pathname === "/community/upload") return await putMedia(request, env);
      const media = url.pathname.match(/^\/community\/f\/(\d{1,19})$/);
      if (media && (request.method === "GET" || request.method === "DELETE")) {
        return await useMedia(request, env, media[1]);
      }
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

// Reading their own profile makes Firestore check the token, so the uid can be trusted.
async function member(request) {
  const user = signedIn(request);
  if (!user) throw fail(401, "Sign in first.");
  await readDoc(user, `community_users/${user.uid}`);
  return user;
}

async function putMedia(request, env) {
  const user = await member(request);
  const length = Number(request.headers.get("Content-Length"));
  if (!length || !request.body) throw fail(411, "Empty file.");
  if (length > MAX_MEDIA_BYTES) throw fail(413, "That file is too big.");
  // A release holds 1000 files, so each day gets its own.
  const tag = `community-${new Date().toISOString().slice(0, 10)}`;
  // The owner is part of the name: only they may delete the file.
  const name = `c_${user.uid}_${crypto.randomUUID()}.bin`;
  const id = await store(env, await releaseId(env, tag), name, "application/octet-stream", request, length);
  return Response.json({ id });
}

async function useMedia(request, env, id) {
  const user = await member(request);
  const api = `https://api.github.com/repos/${REPO}/releases/assets/${id}`;
  const found = await github(env, api);
  if (found.status === 404) {
    if (request.method === "DELETE") return new Response(null, { status: 204 });
    throw fail(404, "File not found.");
  }
  if (!found.ok) throw fail(502, "Could not reach the files.");
  const { name, size } = await found.json();
  // This repo holds the store's APKs too; these routes must never touch them.
  if (!/^c_[A-Za-z0-9]+_[0-9a-f-]+\.bin$/.test(name)) throw fail(404, "File not found.");

  if (request.method === "DELETE") {
    if (!name.startsWith(`c_${user.uid}_`)) throw fail(403, "Only the sender can delete this file.");
    const gone = await github(env, api, { method: "DELETE" });
    if (!gone.ok && gone.status !== 404) throw fail(502, "Could not delete the file.");
    return new Response(null, { status: 204 });
  }
  const file = await openAsset(env, id);
  return new Response(file.body, {
    headers: { "Content-Type": "application/octet-stream", "Content-Length": String(size) },
  });
}

async function releaseId(env, tag = TAG, name = "Store APKs") {
  const api = `https://api.github.com/repos/${REPO}/releases`;
  let res = await github(env, `${api}/tags/${tag}`);
  if (res.status === 404) {
    const title = tag === TAG ? name : tag;
    res = await github(env, api, { method: "POST", body: JSON.stringify({ tag_name: tag, name: title }) });
    // Someone else may have made it a moment ago.
    if (res.status === 422) res = await github(env, `${api}/tags/${tag}`);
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
  if (length > MAX_BYTES) throw fail(413, "That part is over 100 MB.");

  const label = (url.searchParams.get("app") || "app").replace(/[^A-Za-z0-9._-]/g, "_").slice(0, 80);
  const name = `${label}-${crypto.randomUUID()}.apk`;
  const release = await releaseId(env);
  const id = await store(env, release, name, "application/vnd.android.package-archive", request, length);
  return Response.json({ id });
}

async function store(env, release, name, type, request, length) {
  const pipe = new FixedLengthStream(length);
  const sending = request.body.pipeTo(pipe.writable);
  const res = await github(env, `https://uploads.github.com/repos/${REPO}/releases/${release}/assets?name=${name}`, {
    method: "POST",
    headers: { "Content-Type": type },
    body: pipe.readable,
    duplex: "half",
  });
  if (!res.ok) throw fail(502, `GitHub upload failed (${res.status}).`);
  await sending;
  return (await res.json()).id;
}

async function download(request, url, env, parts) {
  if (parts.length > MAX_PARTS) throw fail(404, "File not found.");
  const user = signedIn(request);
  const allowed = (user && (await isAdmin(user))) || (await isPublished(url.origin + url.pathname));
  if (!allowed) throw fail(403, "This app is not available.");

  // Sizes first, so the app can show progress and notice a cut-off download.
  let total = 0;
  if (parts.length > 1) {
    const release = await github(env, `https://api.github.com/repos/${REPO}/releases/tags/${TAG}`);
    if (!release.ok) throw fail(502, "Could not reach the files.");
    const sizes = new Map((await release.json()).assets.map((a) => [String(a.id), a.size]));
    for (const id of parts) {
      if (!sizes.has(id)) throw fail(404, "File not found.");
      total += sizes.get(id);
    }
  }

  const first = await openAsset(env, parts[0]);
  const headers = { "Content-Type": "application/vnd.android.package-archive" };
  if (parts.length === 1) {
    const length = first.headers.get("Content-Length");
    if (length) headers["Content-Length"] = length;
    return new Response(first.body, { headers });
  }

  // Join the parts into one stream, opening each only when the one before is done.
  const pipe = new FixedLengthStream(total);
  (async () => {
    let file = first;
    for (let i = 0; i < parts.length; i++) {
      if (i > 0) file = await openAsset(env, parts[i]);
      await file.body.pipeTo(pipe.writable, { preventClose: true });
    }
    await pipe.writable.close();
  })().catch((error) => {
    console.log(error.stack || error);
    pipe.writable.abort(error).catch(() => {});
  });
  return new Response(pipe.readable, { headers });
}

// GitHub answers with a short-lived private link; we fetch it here so nobody sees it.
async function openAsset(env, assetId) {
  const asset = await github(env, `https://api.github.com/repos/${REPO}/releases/assets/${assetId}`, {
    headers: { Accept: "application/octet-stream" },
    redirect: "manual",
  });
  const location = asset.headers.get("Location");
  const file = location ? await fetch(location) : asset;
  if (!file.ok) throw fail(404, "File not found.");
  return file;
}
