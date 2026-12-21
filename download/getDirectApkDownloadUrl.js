export function getDirectApkDownloadUrl(owner, repo) {
  const cleanOwner = String(owner || "").trim().replace(/^\/+|\/+$/g, "");
  const cleanRepo = String(repo || "").trim().replace(/^\/+|\/+$/g, "");
  if (!cleanOwner || !cleanRepo) {
    throw new Error("GitHub owner and repository name are required.");
  }
  return `https://github.com/${cleanOwner}/${cleanRepo}/releases/latest/download/neon-chat-latest.apk`;
}
