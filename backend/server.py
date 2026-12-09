"""NewsRadar backend, standard library only: nothing to install, nothing for Windows to block.

Run it with:   python server.py
Then open:     http://localhost:8000/health

It does the same job as main.py (reads Google News, asks Gemini to rate each story 0-15,
answers the two follow-up questions), but without FastAPI, pydantic or requests.
"""
import getpass
import hashlib
import json
import os
import re
import sys
import threading
import time
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor
from html import unescape
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.error import HTTPError
from urllib.parse import parse_qs, quote_plus, urlparse
from urllib.request import Request, urlopen

GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "").strip()
# Leave GEMINI_MODEL empty: the server then finds the newest free Gemini Flash model by itself.
GEMINI_MODEL = os.getenv("GEMINI_MODEL", "").strip()
GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
PORT = int(os.getenv("PORT", "8000"))
CACHE_TTL = 600  # seconds
RETRY_TTL = 60   # when the AI failed, ask again soon instead of keeping weak scores for 10 minutes

LANGS = {"en": "English", "fr": "French", "ar": "Arabic"}
MARKETS = ["oil", "gold", "stocks", "currencies", "crypto"]

# Politics is ALWAYS included, whatever topics the user picks.
POLITICS = {
    "en": "Trump OR \"White House\" OR government OR parliament",
    "fr": "gouvernement OR politique OR président OR parlement",
    "ar": "الحكومة OR السياسة OR الرئيس OR البرلمان",
}

TOPICS = {
    "economy": {"en": "economy OR markets", "fr": "économie OR marchés", "ar": "اقتصاد OR أسواق"},
    "energy": {"en": "oil OR energy", "fr": "pétrole OR énergie", "ar": "نفط OR طاقة"},
    "technology": {"en": "technology", "fr": "technologie", "ar": "تكنولوجيا"},
    "business": {"en": "business OR companies", "fr": "entreprises", "ar": "شركات"},
    "crypto": {"en": "bitcoin OR crypto", "fr": "bitcoin OR crypto", "ar": "بيتكوين"},
    "science": {"en": "science", "fr": "science", "ar": "علوم"},
    "health": {"en": "health", "fr": "santé", "ar": "صحة"},
    "sports": {"en": "sports", "fr": "sport", "ar": "رياضة"},
    "entertainment": {"en": "entertainment", "fr": "divertissement", "ar": "ترفيه"},
    "world": {"en": "world news", "fr": "international", "ar": "أخبار العالم"},
}

# ---------- cache (in memory only, no database) ----------
_cache = {}
_lock = threading.Lock()
_feed_lock = threading.Lock()


def _get(key):
    with _lock:
        hit = _cache.get(key)
    if hit and time.time() - hit[0] < hit[2]:
        return hit[1]
    return None


def _put(key, value, ttl=CACHE_TTL):
    with _lock:
        _cache[key] = (time.time(), value, ttl)


# ---------- web requests ----------
class ApiError(Exception):
    def __init__(self, status, text):
        super().__init__(f"HTTP {status}: {text[:200]}")
        self.status = status
        self.text = text


class GeminiKeyError(Exception):
    """The key itself is refused: trying other models is pointless."""


def _open(req, timeout):
    try:
        with urlopen(req, timeout=timeout) as r:
            return r.read()
    except HTTPError as e:
        raise ApiError(e.code, e.read().decode("utf-8", "replace")) from None


def gnews_url(query, lang, country):
    q = quote_plus(f"{query} when:1d")
    return f"https://news.google.com/rss/search?q={q}&hl={lang}&gl={country}&ceid={country}:{lang}"


def fetch_rss(url, category, limit=8):
    try:
        root = ET.fromstring(_open(Request(url, headers={"User-Agent": "Mozilla/5.0"}), 10))
    except Exception as e:
        print("[rss] failed:", e)
        return []
    items = []
    for it in root.iter("item"):
        title = (it.findtext("title") or "").strip()
        link = (it.findtext("link") or "").strip()
        if not title or not link:
            continue
        src = it.find("source")
        source = src.text.strip() if src is not None and src.text else "Unknown"
        if title.endswith(" - " + source):  # Google News appends the source to the title
            title = title[: -len(source) - 3]
        summary = re.sub(r"<[^>]+>", " ", unescape(it.findtext("description") or ""))
        summary = re.sub(r"\s+", " ", summary).strip()
        items.append({
            "id": hashlib.md5(link.encode()).hexdigest()[:12],
            "title": title,
            "summary": summary if summary.lower() != title.lower() else "",
            "source": source,
            "url": link,
            "published": it.findtext("pubDate") or "",
            "category": category,
        })
        if len(items) >= limit:
            break
    return items


# ---------- AI (free Gemini tier) ----------
def _model_candidates():
    """Models to try, best first: the one forced by GEMINI_MODEL, then the newest Flash models this key can use."""
    found = _get("models")
    if found is None:
        found = []
        try:
            req = Request(f"{GEMINI_BASE}/models?pageSize=200", headers={"x-goog-api-key": GEMINI_API_KEY})
            ranked = []
            for m in json.loads(_open(req, 15)).get("models", []):
                name = m.get("name", "").split("/")[-1]
                match = re.fullmatch(r"gemini-(\d+(?:\.\d+)*)-flash(-lite)?", name)
                if match and "generateContent" in m.get("supportedGenerationMethods", []):
                    version = tuple(int(x) for x in match.group(1).split("."))
                    ranked.append((version, 1 if match.group(2) else 0, name))
            # newest version first; for the same version the full Flash before Flash-Lite
            ranked.sort(key=lambda t: (t[0], -t[1]), reverse=True)
            found = [t[2] for t in ranked][:4]
            print("[gemini] models found:", found)
        except Exception as e:
            print("[gemini] could not list models:", e)
        _put("models", found, 3600 if found else RETRY_TTL)
    out = ([GEMINI_MODEL] if GEMINI_MODEL else []) + [m for m in found if m != GEMINI_MODEL]
    return out or ["gemini-2.5-flash"]


def _gemini(prompt, as_json):
    body = {"contents": [{"parts": [{"text": prompt}]}], "generationConfig": {"temperature": 0.2}}
    if as_json:
        body["generationConfig"]["responseMimeType"] = "application/json"
    data = json.dumps(body).encode("utf-8")
    last = None
    deadline = time.time() + 45  # never keep the phone waiting more than ~45 s for the AI in total
    for model in _model_candidates():
        if last is not None and time.time() > deadline:
            break
        try:
            req = Request(f"{GEMINI_BASE}/models/{model}:generateContent", data=data, method="POST",
                          headers={"Content-Type": "application/json", "x-goog-api-key": GEMINI_API_KEY})
            answer = json.loads(_open(req, 25))
            parts = answer["candidates"][0]["content"]["parts"]
            return "".join(p.get("text", "") for p in parts if not p.get("thought"))
        except ApiError as e:
            if e.status in (401, 403) or "API_KEY_INVALID" in e.text:
                raise GeminiKeyError(f"Gemini refused the key: {e}") from None
            last = e
            print(f"[gemini] model {model} failed: {e}")
        except Exception as e:
            last = e
            print(f"[gemini] model {model} failed: {e}")
    raise last or RuntimeError("no Gemini model available")


def _json_array(text):
    text = text.strip()
    start, end = text.find("["), text.rfind("]")
    return json.loads(text[start:end + 1]) if start != -1 and end > start else []


# ---------- scoring ----------
# Used only when the AI is not available. Latin words match whole words (plus s / es / ed / ing),
# Arabic words match anywhere in the text.
KEYWORDS = {
    "war": 4, "guerre": 4, "حرب": 4, "nuclear": 4, "nucléaire": 4, "نووي": 4, "crash": 4,
    "hormuz": 4, "ormuz": 4, "هرمز": 4,
    "attack": 3, "strike": 3, "sanction": 3, "iran": 3, "iranian": 3, "إيران": 3,
    "oil": 3, "pétrole": 3, "نفط": 3, "ceasefire": 3, "inflation": 3, "tariff": 3, "interest rate": 3,
    "tanker": 3, "pétrolier": 3, "ناقلة": 3,
    "explosion": 3, "blast": 3, "bomb": 3, "انفجار": 3, "قصف": 3,
    "missile": 3, "صاروخ": 3, "blockade": 3, "opec": 3, "recession": 3,
    "strait": 2, "détroit": 2, "مضيق": 2, "fire": 2, "حريق": 2,
    "gas": 2, "lng": 2, "gaz": 2, "غاز": 2, "drone": 2,
    "israel": 2, "gaza": 2, "russia": 2, "ukraine": 2, "emergency": 2,
    "trump": 2, "ترامب": 2, "election": 2, "bitcoin": 2,
    "president": 1, "président": 1,
}
MARKET_HINTS = {
    "oil": ["oil", "pétrole", "نفط", "iran", "iranian", "إيران", "opec", "hormuz", "ormuz", "هرمز",
            "tanker", "pétrolier", "ناقلة", "gas", "lng", "gaz", "غاز", "crude", "brent"],
    "gold": ["gold", "ذهب", "or noir"],
    "stocks": ["stocks", "wall street", "nasdaq", "bourse", "أسهم"],
    "currencies": ["dollar", "euro", "currency", "tariff", "devise"],
    "crypto": ["bitcoin", "crypto", "بيتكوين"],
}


def _has(text, word):
    if word.isascii():
        return re.search(rf"\b{re.escape(word)}(?:s|es|ed|ing)?\b", text) is not None
    return word in text


def heuristic_score(item):
    text = f"{item['title']} {item['summary']}".lower()
    item["score"] = min(15, 3 + sum(w for k, w in KEYWORDS.items() if _has(text, k)))
    item["markets"] = [m for m, hints in MARKET_HINTS.items() if any(_has(text, h) for h in hints)]
    item["why"] = ""


def level(score):
    if score >= 14:
        return "critical"
    if score >= 12:
        return "high"
    if score >= 10:
        return "watch"
    return "none"


def score_items(items, lang):
    """Returns (items, ai_ok). ai_ok is False when the AI was needed but failed."""
    done = False
    if GEMINI_API_KEY and items:
        try:
            lines = "\n".join(f"{i}. {it['title']} ({it['source']})" for i, it in enumerate(items))
            prompt = (
                "You are a news editor and market analyst. Rate each headline from 0 to 15 for importance.\n"
                "0-4 noise, 5-9 notable, 10-11 important, 12-13 very important, 14-15 critical.\n"
                "Add points when a statement or decision by a leader or government can move oil, gold, "
                "stocks, currencies or crypto.\n"
                'Return a JSON array like [{"i": 0, "score": 12, "markets": ["oil"], '
                f'"why": "one short sentence in {LANGS[lang]}"}}].\n'
                f"markets is a list taken from {MARKETS} (empty if none).\n\nHeadlines:\n{lines}"
            )
            for row in _json_array(_gemini(prompt, as_json=True)):
                i = int(row["i"])
                if 0 <= i < len(items):
                    items[i]["score"] = max(0, min(15, int(row["score"])))
                    items[i]["markets"] = [m for m in row.get("markets", []) if m in MARKETS]
                    items[i]["why"] = str(row.get("why", ""))
            done = True
        except Exception as e:
            print("[ai] scoring failed, using keyword scores:", e)
            done = False
    for it in items:
        if not done or "score" not in it:
            heuristic_score(it)
        it["level"] = level(it["score"])
    return items, (done or not GEMINI_API_KEY)


def collect(chosen, lang, country):
    """Reads politics + every chosen topic at the same time, so one slow feed does not slow the others."""
    jobs = [(POLITICS[lang], "politics", 12)] + [(TOPICS[t][lang], t, 8) for t in chosen]
    with ThreadPoolExecutor(max_workers=6) as pool:
        results = list(pool.map(lambda j: fetch_rss(gnews_url(j[0], lang, country), j[1], j[2]), jobs))
    return [it for r in results for it in r]


# ---------- the four endpoints ----------
def health():
    return {"ok": True, "ai": bool(GEMINI_API_KEY), "models": _model_candidates() if GEMINI_API_KEY else []}


def feed(topics="economy,technology", lang="en", country="US", min_score=5):
    lang = lang if lang in LANGS else "en"
    chosen = [t for t in topics.split(",") if t in TOPICS]
    key = f"feed:{lang}:{country}:{','.join(sorted(chosen))}"
    items = _get(key)
    if items is None:
        with _feed_lock:  # a second request for the same feed waits and then reuses the result
            items = _get(key)
            if items is None:
                t0 = time.time()
                raw = collect(chosen, lang, country) or collect(chosen, lang, "US")  # fallback edition
                t1 = time.time()
                seen, unique = set(), []
                for it in raw:
                    k = it["title"].lower()
                    if k not in seen:
                        seen.add(k)
                        unique.append(it)
                items, ai_ok = score_items(unique[:40], lang)
                items.sort(key=lambda x: x["score"], reverse=True)
                _put(key, items, CACHE_TTL if ai_ok else RETRY_TTL)
                print(f"[feed] {len(raw)} headlines in {t1 - t0:.1f}s, scored in {time.time() - t1:.1f}s (AI ok: {ai_ok})")
    return [it for it in items if it["score"] >= min_score]


def explain(req):
    title = str(req.get("title", "")).strip()
    summary = str(req.get("summary", ""))
    source = str(req.get("source", ""))
    mode = req.get("mode", "search")
    lang = req.get("lang", "en")
    lang = lang if lang in LANGS else "en"

    extra = " markets OR oil OR reaction" if mode == "impact" else ""
    related = fetch_rss(gnews_url(title + extra, lang, "US"), "related", 8)
    sources = [{"title": r["title"], "source": r["source"], "url": r["url"]} for r in related]
    if not GEMINI_API_KEY:
        return {"text": "AI key not set on the server. Related reports are listed below.", "sources": sources}

    heads = "\n".join(f"- {r['title']} ({r['source']})" for r in related) or "(no related headlines found)"
    if mode == "impact":
        task = (
            "Explain what is happening in the world because of this news: effects on markets (oil, gold, "
            "stocks, currencies), on other countries and on politics. Clearly separate what the headlines "
            "report as already happened from what is only a likely effect."
        )
    else:
        task = (
            "Give the user more information about this story: background, who is involved, what the "
            "different sources report, and what to watch next."
        )
    prompt = (
        f"{task}\nAnswer in {LANGS[lang]}, in at most 150 words. Use only the story and headlines below; "
        f"do not invent facts.\n\nStory: {title}\n{summary}\nSource: {source}\n\n"
        f"Related headlines:\n{heads}"
    )
    try:
        text = _gemini(prompt, as_json=False)
    except Exception as e:
        print("[ai] explain failed:", e)
        text = "The AI service is not reachable right now. Related reports are listed below."
    return {"text": text, "sources": sources}


# ---------- the web server ----------
class Handler(BaseHTTPRequestHandler):
    server_version = "NewsRadar/1.0"

    def _send(self, status, payload):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        url = urlparse(self.path)
        q = parse_qs(url.query)

        def arg(name, default):
            return q.get(name, [default])[0]

        try:
            if url.path == "/":
                self._send(200, {"name": "NewsRadar", "endpoints": ["/health", "/topics", "/feed", "/explain (POST)"]})
            elif url.path == "/health":
                self._send(200, health())
            elif url.path == "/topics":
                self._send(200, list(TOPICS.keys()))
            elif url.path == "/feed":
                try:
                    min_score = int(arg("min_score", "5"))
                except ValueError:
                    min_score = 5
                self._send(200, feed(arg("topics", "economy,technology"), arg("lang", "en"),
                                     arg("country", "US"), min_score))
            else:
                self._send(404, {"error": "not found"})
        except Exception as e:
            print("[server] error:", repr(e))
            self._send(500, {"error": str(e)})

    def do_POST(self):
        url = urlparse(self.path)
        try:
            if url.path != "/explain":
                self._send(404, {"error": "not found"})
                return
            length = int(self.headers.get("Content-Length", "0"))
            try:
                req = json.loads(self.rfile.read(length) or b"{}")
            except ValueError:
                self._send(400, {"error": "body must be JSON"})
                return
            if not isinstance(req, dict) or not str(req.get("title", "")).strip():
                self._send(400, {"error": "title is required"})
                return
            self._send(200, explain(req))
        except Exception as e:
            print("[server] error:", repr(e))
            self._send(500, {"error": str(e)})


def make_server(host, port):
    server = ThreadingHTTPServer((host, port), Handler)
    server.daemon_threads = True
    return server


def main():
    global GEMINI_API_KEY
    if not GEMINI_API_KEY and sys.stdin.isatty():
        # Typing is hidden, so the key never shows on screen or in a copied log.
        GEMINI_API_KEY = getpass.getpass("Paste your Gemini API key (hidden), or press Enter to run without AI: ").strip()
    try:
        server = make_server("0.0.0.0", PORT)
    except OSError as e:
        print(f"Cannot start on port {PORT}: {e}\nIs the server already running in another window?")
        return
    print(f"NewsRadar backend running on http://0.0.0.0:{PORT}  (AI: {'on' if GEMINI_API_KEY else 'OFF - keyword scores only'})")
    print("Test it: http://localhost:%d/health     Stop it: Ctrl+C" % PORT)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopped.")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
