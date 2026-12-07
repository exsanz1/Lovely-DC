const WORKER_BASE_URL = (import.meta.env.VITE_WORKER_BASE_URL?.trim() ?? "").replace(/\/+$/, "");
const CLOUDINARY_CLOUD_NAME = import.meta.env.VITE_CLOUDINARY_CLOUD_NAME?.trim() ?? "uvxsqxjn";
const CLOUDINARY_UNSIGNED_PRESET = import.meta.env.VITE_CLOUDINARY_UPLOAD_PRESET?.trim() ?? "";

export interface NotifyResult {
  ok: boolean;
  delivered: boolean;
  reason?: string;
  error?: string;
}

interface CloudinarySignResponse {
  ok: boolean;
  cloudName: string;
  apiKey: string;
  timestamp: number;
  folder: string;
  signature: string;
  error?: string;
}

export function getWorkerBaseUrl(): string {
  return WORKER_BASE_URL;
}

export async function notifyPartner(
  idToken: string,
  roomId: string,
  type: "MOMENT" | "MOOD" | "POKE",
): Promise<NotifyResult> {
  if (!WORKER_BASE_URL) {
    return { ok: false, delivered: false, error: "VITE_WORKER_BASE_URL belum dikonfigurasi" };
  }

  const response = await fetch(`${WORKER_BASE_URL}/notify`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${idToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ roomId, type }),
  });

  const data = (await response.json().catch(() => ({}))) as NotifyResult;
  if (!response.ok) {
    throw new Error(data.error || `Gagal mengirim notifikasi (HTTP ${response.status})`);
  }
  return data;
}

/**
 * Uploads compressed JPEG Blob to Cloudinary.
 * Primary path: Signed Upload via Cloudflare Worker (`POST /cloudinary-sign`) — 100% secure & matches Android Phase 1.
 * Fallback path: Unsigned preset ONLY if explicitly configured via `VITE_CLOUDINARY_UPLOAD_PRESET` and Worker sign is absent.
 */
export async function uploadMomentImage(
  idToken: string,
  roomId: string,
  jpegBlob: Blob,
): Promise<string> {
  const fileName = `moment_${Date.now()}.jpg`;

  if (WORKER_BASE_URL) {
    const signRes = await fetch(`${WORKER_BASE_URL}/cloudinary-sign`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${idToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ roomId }),
    });

    const signData = (await signRes.json().catch(() => ({}))) as CloudinarySignResponse;
    if (signRes.ok && signData.ok && signData.signature) {
      const form = new FormData();
      form.append("api_key", signData.apiKey);
      form.append("timestamp", String(signData.timestamp));
      form.append("folder", signData.folder);
      form.append("signature", signData.signature);
      form.append("file", jpegBlob, fileName);

      return postToCloudinary(signData.cloudName, form);
    }

    // If signed upload failed and no unsigned fallback preset exists, surface clear error
    if (!CLOUDINARY_UNSIGNED_PRESET) {
      throw new Error(signData.error || `Gagal meminta izin upload (HTTP ${signRes.status})`);
    }
  }

  if (!CLOUDINARY_CLOUD_NAME || !CLOUDINARY_UNSIGNED_PRESET) {
    throw new Error("Konfigurasi upload Cloudinary / Worker belum lengkap di .env");
  }

  const unsignedForm = new FormData();
  unsignedForm.append("upload_preset", CLOUDINARY_UNSIGNED_PRESET);
  unsignedForm.append("file", jpegBlob, fileName);
  return postToCloudinary(CLOUDINARY_CLOUD_NAME, unsignedForm);
}

async function postToCloudinary(cloudName: string, form: FormData): Promise<string> {
  const res = await fetch(`https://api.cloudinary.com/v1_1/${cloudName}/image/upload`, {
    method: "POST",
    body: form,
  });

  const body = (await res.json().catch(() => ({}))) as {
    secure_url?: string;
    error?: { message?: string };
  };

  if (!res.ok) {
    throw new Error(body.error?.message || `Gagal upload gambar ke Cloudinary (HTTP ${res.status})`);
  }

  if (
    !body.secure_url ||
    !body.secure_url.startsWith(`https://res.cloudinary.com/${cloudName}/image/upload/`)
  ) {
    throw new Error("Cloudinary tidak mengembalikan secure_url yang valid");
  }

  return body.secure_url;
}
