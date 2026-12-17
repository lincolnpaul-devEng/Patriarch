// Supabase Edge Function: notify-call
// Dispatches high-priority, data-only FCM HTTP v1 wakeups for incoming/cancelled peer calls.
// Uses FIREBASE_SERVICE_ACCOUNT_JSON secret when configured; degrades gracefully if absent.

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

function base64UrlEncode(data: Uint8Array | string): string {
  const binary = typeof data === "string" ? new TextEncoder().encode(data) : data;
  let str = "";
  for (let i = 0; i < binary.length; i++) {
    str += String.fromCharCode(binary[i]);
  }
  return btoa(str).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function parseServiceAccount(raw: string): ServiceAccount | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  try {
    const parsed = JSON.parse(trimmed);
    if (parsed?.project_id && parsed?.client_email && parsed?.private_key) {
      return parsed as ServiceAccount;
    }
  } catch {
    try {
      const decoded = atob(trimmed);
      const parsed = JSON.parse(decoded);
      if (parsed?.project_id && parsed?.client_email && parsed?.private_key) {
        return parsed as ServiceAccount;
      }
    } catch {
      return null;
    }
  }
  return null;
}

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const normalized = pem
    .replace(/\\n/g, "\n")
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const binaryString = atob(normalized);
  const bytes = new Uint8Array(binaryString.length);
  for (let i = 0; i < binaryString.length; i++) {
    bytes[i] = binaryString.charCodeAt(i);
  }
  return bytes.buffer;
}

async function fetchGoogleFcmAccessToken(sa: ServiceAccount): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const header = base64UrlEncode(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = base64UrlEncode(
    JSON.stringify({
      iss: sa.client_email,
      sub: sa.client_email,
      aud: "https://oauth2.googleapis.com/token",
      scope: "https://www.googleapis.com/auth/firebase.messaging",
      iat: now,
      exp: now + 3600,
    })
  );
  const signingInput = `${header}.${payload}`;
  const cryptoKey = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    new TextEncoder().encode(signingInput)
  );
  const assertion = `${signingInput}.${base64UrlEncode(new Uint8Array(signature))}`;

  const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  if (!tokenRes.ok) {
    const errText = await tokenRes.text();
    throw new Error(`Google OAuth2 failed (${tokenRes.status}): ${errText}`);
  }
  const tokenJson = await tokenRes.json();
  if (!tokenJson?.access_token) {
    throw new Error("Missing access_token from Google OAuth2");
  }
  return tokenJson.access_token as string;
}

function collectCandidateIds(rawIds: Array<string | null | undefined>): string[] {
  const out = new Set<string>();
  for (const raw of rawIds) {
    if (!raw || typeof raw !== "string") continue;
    const trimmed = raw.trim();
    if (!trimmed) continue;
    out.add(trimmed);
    out.add(trimmed.toLowerCase());
  }
  return Array.from(out);
}

async function resolveProfileByAnyId(
  supabaseUrl: string,
  serviceKey: string,
  participantId: string
): Promise<{
  user_id?: string;
  student_id?: string;
  university_email?: string;
  full_name?: string;
  avatar_url?: string;
} | null> {
  const clean = participantId.trim();
  if (!clean) return null;
  const enc = encodeURIComponent(clean);
  const filter = clean.includes("@")
    ? `university_email.ilike.${enc}`
    : `user_id.eq.${enc},student_id.eq.${enc},university_email.ilike.${enc}`;
  const res = await fetch(
    `${supabaseUrl}/rest/v1/campusprofile?or=(${filter})&select=user_id,student_id,university_email,full_name,avatar_url&limit=1`,
    { headers: { apikey: serviceKey, Authorization: `Bearer ${serviceKey}` } }
  );
  if (!res.ok) return null;
  const rows = await res.json();
  return Array.isArray(rows) && rows.length > 0 ? rows[0] : null;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
    const jwt = req.headers.get("Authorization")?.match(/^Bearer (.+)$/i)?.[1];

    if (!supabaseUrl || !anonKey || !serviceKey || !jwt || jwt === anonKey) {
      return new Response(
        JSON.stringify({ error: "Authentication required" }),
        { status: 401, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }

    const authResponse = await fetch(`${supabaseUrl}/auth/v1/user`, {
      headers: { apikey: anonKey, Authorization: `Bearer ${jwt}` },
    });
    if (!authResponse.ok) {
      return new Response(
        JSON.stringify({ error: "Invalid session" }),
        { status: 401, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }
    const authenticatedUser = await authResponse.json();
    const { sessionId, event = "RINGING", reason = "" } = await req.json();
    if (!sessionId || typeof sessionId !== "string") {
      return new Response(
        JSON.stringify({ error: "sessionId is required" }),
        { status: 400, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }

    const sessionRes = await fetch(
      `${supabaseUrl}/rest/v1/campus_call_sessions?id=eq.${encodeURIComponent(sessionId.trim())}&select=*&limit=1`,
      { headers: { apikey: serviceKey, Authorization: `Bearer ${serviceKey}` } }
    );
    if (!sessionRes.ok) {
      throw new Error("Call session lookup failed");
    }
    const sessionRows = await sessionRes.json();
    const callSession = Array.isArray(sessionRows) && sessionRows.length > 0 ? sessionRows[0] : null;
    if (!callSession) {
      return new Response(
        JSON.stringify({ error: "Call session not found" }),
        { status: 404, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }

    const callerProfile = await resolveProfileByAnyId(supabaseUrl, serviceKey, authenticatedUser.id);
    const requesterIds = new Set(
      collectCandidateIds([
        authenticatedUser.id,
        authenticatedUser.email,
        callerProfile?.user_id,
        callerProfile?.student_id,
        callerProfile?.university_email,
      ])
    );

    const sessionCallerId = String(callSession.caller_id || "").trim();
    const sessionCalleeId = String(callSession.callee_id || "").trim();
    const isCaller = requesterIds.has(sessionCallerId.toLowerCase());
    const isCallee = requesterIds.has(sessionCalleeId.toLowerCase());
    if (!isCaller && !isCallee) {
      return new Response(
        JSON.stringify({ error: "Not a participant of this call" }),
        { status: 403, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }

    const normalizedEvent = String(event || "RINGING").trim().toUpperCase();
    const saRaw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON") ?? "";
    const serviceAccount = parseServiceAccount(saRaw);
    if (!serviceAccount) {
      return new Response(
        JSON.stringify({ ok: true, delivered: 0, reason: "fcm_not_configured" }),
        { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }

    // Determine recipient (usually caller notifying callee)
    const targetId = isCaller ? sessionCalleeId : sessionCallerId;
    const recipientProfile = await resolveProfileByAnyId(supabaseUrl, serviceKey, targetId);
    const recipientLookupIds = collectCandidateIds([
      targetId,
      recipientProfile?.user_id,
      recipientProfile?.student_id,
      recipientProfile?.university_email,
    ]);

    if (recipientLookupIds.length === 0) {
      return new Response(
        JSON.stringify({ ok: true, delivered: 0, reason: "no_recipient_ids" }),
        { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }

    const inClause = recipientLookupIds.map((id) => `"${id.replace(/"/g, "")}"`).join(",");
    const tokenRes = await fetch(
      `${supabaseUrl}/rest/v1/campus_device_push_tokens?user_id=in.(${encodeURIComponent(inClause)})&select=user_id,fcm_token`,
      { headers: { apikey: serviceKey, Authorization: `Bearer ${serviceKey}` } }
    );
    const tokenRows: Array<{ user_id: string; fcm_token: string }> = tokenRes.ok ? await tokenRes.json() : [];
    const uniqueTokens = Array.from(
      new Set(tokenRows.map((r) => String(r.fcm_token || "").trim()).filter(Boolean))
    );

    if (uniqueTokens.length === 0) {
      return new Response(
        JSON.stringify({ ok: true, delivered: 0, reason: "no_registered_devices" }),
        { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } }
      );
    }

    const resolvedCallerProfile = isCaller
      ? callerProfile
      : await resolveProfileByAnyId(supabaseUrl, serviceKey, sessionCallerId);
    const verifiedCallerName = String(
      resolvedCallerProfile?.full_name || callSession.caller_name || ""
    ).trim();
    const verifiedCallerAvatarUrl = String(resolvedCallerProfile?.avatar_url || "").trim();

    const accessToken = await fetchGoogleFcmAccessToken(serviceAccount);
    const pushType = normalizedEvent === "CANCELLED" ? "CALL_CANCELLED" : "INCOMING_CALL";
    const dataPayload: Record<string, string> = {
      type: pushType,
      callSessionId: String(callSession.id),
      peerId: sessionCallerId,
      calleeId: sessionCalleeId,
      callerName: verifiedCallerName,
      callerAvatarUrl: verifiedCallerAvatarUrl,
      callerRole: "Campus Call",
      isVideo: String(callSession.media_kind || "").toUpperCase() === "VIDEO" ? "true" : "false",
      createdAtEpochMs: String(callSession.created_at_epoch_ms || Date.now()),
      reason: String(reason || ""),
    };

    let delivered = 0;
    const staleTokens: string[] = [];

    await Promise.all(
      uniqueTokens.map(async (fcmToken) => {
        const fcmRes = await fetch(
          `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(serviceAccount.project_id)}/messages:send`,
          {
            method: "POST",
            headers: {
              Authorization: `Bearer ${accessToken}`,
              "Content-Type": "application/json",
            },
            body: JSON.stringify({
              message: {
                token: fcmToken,
                // Strictly data-only payload so Android always invokes FirebaseMessagingService
                // even when the app is backgrounded or killed.
                data: dataPayload,
                android: {
                  priority: "HIGH",
                  ttl: "45s",
                  direct_boot_ok: true,
                },
              },
            }),
          }
        );
        if (fcmRes.ok) {
          delivered += 1;
        } else {
          const errBody = await fcmRes.text();
          if (
            errBody.includes("UNREGISTERED") ||
            errBody.includes("NotRegistered") ||
            errBody.includes("registration token is not valid")
          ) {
            staleTokens.push(fcmToken);
          }
        }
      })
    );

    if (staleTokens.length > 0) {
      const staleIn = staleTokens.map((t) => `"${t.replace(/"/g, "")}"`).join(",");
      await fetch(
        `${supabaseUrl}/rest/v1/campus_device_push_tokens?fcm_token=in.(${encodeURIComponent(staleIn)})`,
        {
          method: "DELETE",
          headers: { apikey: serviceKey, Authorization: `Bearer ${serviceKey}` },
        }
      );
    }

    return new Response(
      JSON.stringify({ ok: true, delivered, totalTokens: uniqueTokens.length }),
      { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } }
    );
  } catch (_err: unknown) {
    return new Response(
      JSON.stringify({ error: "Unable to dispatch call push" }),
      { status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" } }
    );
  }
});
