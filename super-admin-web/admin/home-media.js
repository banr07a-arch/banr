import { httpsUrl } from "../managed-content.js";

// This existing admin-only upload endpoint stores public display media.
export async function uploadDisplayImage(client, token, file) {
  if (!["image/png", "image/jpeg", "image/webp"].includes(file.type)) {
    throw new Error("Choose a PNG, JPG or WebP image.");
  }
  if (!file.size || file.size > 5 * 1024 * 1024) throw new Error("Choose an image up to 5 MB.");
  let bitmap;
  try { bitmap = await createImageBitmap(file); }
  catch { throw new Error("Choose a valid image file."); }
  const dimensions = bitmap.width + " x " + bitmap.height + " px";
  bitmap.close();
  const body = new FormData();
  body.set("image", file);
  const result = await client.functions.invoke("banr-banner-upload", {
    body, headers: { "x-banr-admin-session": token },
  });
  if (result.error) {
    const details = await result.error.context?.json().catch(() => null);
    throw new Error(details?.error || "Upload failed. Try again.");
  }
  const url = httpsUrl(result.data?.url);
  if (!url) throw new Error("Upload did not return an image.");
  return { url, dimensions };
}
