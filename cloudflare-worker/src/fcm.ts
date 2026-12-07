import type { FcmSendResult } from "./types";

interface FcmErrorBody {
  error?: {
    code?: number;
    status?: string;
    details?: Array<{ errorCode?: string }>;
  };
}

interface FcmSuccessBody {
  name?: string;
}

/**
 * Sends an Android High-Priority Data-Only Message via FCM HTTP v1 API.
 * Intentionally omits the `notification` block so Android always invokes
 * `LdrFirebaseMessagingService.onMessageReceived()` even in background/doze.
 */
export async function sendFcmDataMessage(
  projectId: string,
  accessToken: string,
  fcmToken: string,
  data: Record<string, string>,
): Promise<FcmSendResult> {
  const url = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/messages:send`;

  const response = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json; charset=utf-8",
    },
    body: JSON.stringify({
      message: {
        token: fcmToken,
        android: {
          priority: "HIGH",
          ttl: "86400s",
        },
        data,
      },
    }),
  });

  if (response.ok) {
    const body = (await response.json()) as FcmSuccessBody;
    return {
      sent: true,
      messageId: body.name,
    };
  }

  let errorCode = `HTTP_${response.status}`;
  try {
    const errBody = (await response.json()) as FcmErrorBody;
    const fcmDetailCode = errBody.error?.details?.find((d) => d.errorCode)?.errorCode;
    errorCode = fcmDetailCode ?? errBody.error?.status ?? errorCode;
  } catch {
    // Ignore non-JSON error body
  }

  return {
    sent: false,
    errorCode,
  };
}
