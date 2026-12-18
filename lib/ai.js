const WINDOWS = new Map();
const WINDOW_MS = 60_000;
const MAX_REQUESTS = 18;

export function sendJson(res, status, payload) {
  res.status(status);
  res.setHeader("content-type", "application/json; charset=utf-8");
  res.setHeader("cache-control", "no-store");
  res.setHeader("x-content-type-options", "nosniff");
  return res.send(JSON.stringify(payload));
}

export function allowRequest(req, now = Date.now()) {
  const forwarded = req.headers["x-forwarded-for"];
  const ip = (Array.isArray(forwarded) ? forwarded[0] : forwarded || req.socket?.remoteAddress || "unknown")
    .split(",")[0].trim();
  const current = WINDOWS.get(ip);
  if (!current || now - current.started >= WINDOW_MS) {
    WINDOWS.set(ip, { started: now, count: 1 });
    return true;
  }
  if (current.count >= MAX_REQUESTS) return false;
  current.count += 1;
  return true;
}

export async function groqCompletion({ model, messages, temperature = 0.2, maxTokens = 1200 }) {
  // GROK_API_KEY is the preferred project secret name. Keep GROQ_API_KEY
  // as a backwards-compatible fallback for existing deployments.
  const key = process.env.GROK_API_KEY || process.env.GROQ_API_KEY;
  if (!key) {
    const error = new Error("AI service is not configured. Add GROK_API_KEY to the Vercel project environment.");
    error.status = 503;
    throw error;
  }

  let response;
  try {
    response = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        authorization: `Bearer ${key}`,
        "content-type": "application/json"
      },
      body: JSON.stringify({
        model,
        messages,
        temperature,
        max_tokens: maxTokens
      })
    });
  } catch {
    const error = new Error("Could not reach the AI service. Check the connection and try again.");
    error.status = 502;
    throw error;
  }

  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(response.status === 429
      ? "Groq is busy or the account rate limit was reached. Try again shortly."
      : "Groq returned an error. Check the model and API key configuration.");
    error.status = response.status === 429 ? 429 : 502;
    throw error;
  }

  const text = payload?.choices?.[0]?.message?.content;
  if (typeof text !== "string" || !text.trim()) {
    const error = new Error("Groq returned an empty response.");
    error.status = 502;
    throw error;
  }
  return text.trim();
}

export async function geminiVisionOcr({ image, mimeType = "image/jpeg" }) {
  const key = process.env.GEMINI_API_KEY;
  if (!key) {
    const error = new Error("Gemini OCR is not configured. Add GEMINI_API_KEY to the Vercel project environment.");
    error.status = 503;
    throw error;
  }
  const match = /^data:(image\/(?:jpeg|png|webp));base64,([A-Za-z0-9+/=]+)$/.exec(image || "");
  if (!match || match[1] !== mimeType) {
    const error = new Error("Gemini OCR received an invalid image.");
    error.status = 400;
    throw error;
  }
  let response;
  try {
    response = await fetch("https://generativelanguage.googleapis.com/v1beta/models/" +
      encodeURIComponent(process.env.GEMINI_OCR_MODEL || "gemini-2.5-flash") +
      ":generateContent?key=" + encodeURIComponent(key), {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        contents: [{
          role: "user",
          parts: [
            { text: "Transcribe all visible text on this complete document page exactly. Prioritise handwriting, cursive notes, textbook print, equations, headings and tables. Preserve reading order, line breaks, bullets and symbols. Do not summarise or correct spelling. Mark only genuinely unreadable spans as [unclear]. Return only the transcription." },
            { inline_data: { mime_type: mimeType, data: match[2] } }
          ]
        }],
        generationConfig: { temperature: 0.1, maxOutputTokens: 5000 }
      })
    });
  } catch {
    const error = new Error("Could not reach Gemini OCR.");
    error.status = 502;
    throw error;
  }
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(response.status === 429
      ? "Gemini free-tier rate limit reached. Try again later."
      : "Gemini OCR returned an error. Check the API key and model configuration.");
    error.status = response.status === 429 ? 429 : 502;
    throw error;
  }
  const text = payload?.candidates?.[0]?.content?.parts?.map(part => part.text || "").join("").trim();
  if (!text) {
    const error = new Error("Gemini returned an empty OCR result.");
    error.status = 502;
    throw error;
  }
  return text;
}
