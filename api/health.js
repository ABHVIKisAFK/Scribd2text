import { sendJson } from "../lib/ai.js";

export default function handler(req, res) {
  if (req.method !== "GET") {
    res.setHeader("allow", "GET");
    return sendJson(res, 405, { error: "Use GET for the health check." });
  }
  return sendJson(res, 200, {
    ok: true,
    service: "pageforge-ai",
    configured: Boolean(process.env.GEMINI_API_KEY || process.env.GROK_API_KEY || process.env.GROQ_API_KEY)
  });
}
