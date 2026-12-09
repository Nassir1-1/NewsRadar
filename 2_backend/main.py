"""NewsRadar backend: a stateless FastAPI service. No database, only a small in-memory cache."""
import hashlib
import json
import os
import re
import time
import xml.etree.ElementTree as ET
from html import unescape
from urllib.parse import quote_plus

import requests
from fastapi import FastAPI, Query
from pydantic import BaseModel

GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "").strip()
# Leave GEMINI_MODEL empty: the server then finds the newest free Gemini Flash model by itself.
# To force one, set GEMINI_MODEL to a model name taken from Google AI Studio.
GEMINI_MODEL = os.getenv("GEMINI_MODEL", "").strip()
GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
CACHE_TTL = 600  # seconds
RETRY_TTL = 60   # when the AI failed, ask again soon instead of keeping weak scores for 10 minutes

app = FastAPI(title="NewsRadar API")
_cache: dict = {}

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


# ---------- small helpers ----------
def _get(key):
    hit = _cache.get(key)
    if hit and time.time() - hit[0] < hit[2]:
        return hit[1]
    return None


def _put(key, value, ttl=CACHE_TTL):
    _cache[key] = (time.time(), value, ttl)


def gnews_url(query: str, lang: str, country: str) -> str:
    q = quote_plus(f"{query} when:1d")
    return f"https://news.google.com/rss/search?q={q}&hl={lang}&gl={country}&ceid={country}:{lang}"


def fetch_rss(url: str, category: str, limit: int = 8) -> list:
    try:
        r = requests.get(url, timeout=10, headers={"User-Agent": "Mozilla/5.0"})
        r.raise_for_status()
        root = ET.fromstring(r.content)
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
class GeminiKeyError(Exception):
    """The key itself is refused: trying other models is pointless."""


def _model_candidates() -> list:
    """Models to try, best first: the one forced by GEMINI_MODEL, then the newest Flash models this key can use."""
    found = _get("models")
    if found is None:
        found = []
        try:
            r = requests.get(f"{GEMINI_BASE}/models", params={"pageSize": 200},
                             headers={"x-goog-api-key": GEMINI_API_KEY}, timeout=15)
            r.raise_for_status()
            ranked = []
            for m in r.json().get("models", []):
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


def _gemini(prompt: str, as_json: bool) -> str:
    body = {"contents": [{"parts": [{"text": prompt}]}], "generationConfig": {"temperature": 0.2}}
    if as_json:
        body["generationConfig"]["responseMimeType"] = "application/json"
    last = None
    for model in _model_candidates():
        try:
            r = requests.post(f"{GEMINI_BASE}/models/{model}:generateContent",
                              headers={"x-goog-api-key": GEMINI_API_KEY}, json=body, timeout=60)
            if r.status_code in (401, 403) or "API_KEY_INVALID" in r.text:
                raise GeminiKeyError(f"Gemini refused the key ({r.status_code}): {r.text[:200]}")
            r.raise_for_status()
            parts = r.json()["candidates"][0]["content"]["parts"]
            return "".join(p.get("text", "") for p in parts if not p.get("thought"))
        except GeminiKeyError:
            raise
        except Exception as e:
            last = e
            detail = getattr(getattr(e, "response", None), "text", "")[:200]
            print(f"[gemini] model {model} failed: {e} {detail}")
    raise last or RuntimeError("no Gemini model available")


def _json_array(text: str) -> list:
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


def _has(text: str, word: str) -> bool:
    if word.isascii():
        return re.search(rf"\b{re.escape(word)}(?:s|es|ed|ing)?\b", text) is not None
    return word in text


def heuristic_score(item: dict) -> None:
    text = f"{item['title']} {item['summary']}".lower()
    item["score"] = min(15, 3 + sum(w for k, w in KEYWORDS.items() if _has(text, k)))
    item["markets"] = [m for m, hints in MARKET_HINTS.items() if any(_has(text, h) for h in hints)]
    item["why"] = ""


def level(score: int) -> str:
    if score >= 14:
        return "critical"
    if score >= 12:
        return "high"
    if score >= 10:
        return "watch"
    return "none"


def score_items(items: list, lang: str):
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


def collect(chosen: list, lang: str, country: str) -> list:
    items = fetch_rss(gnews_url(POLITICS[lang], lang, country), "politics", 12)
    for t in chosen:
        items += fetch_rss(gnews_url(TOPICS[t][lang], lang, country), t, 8)
    return items


# ---------- endpoints ----------
@app.get("/health")
def health():
    return {"ok": True, "ai": bool(GEMINI_API_KEY), "models": _model_candidates() if GEMINI_API_KEY else []}


@app.get("/topics")
def topics():
    return list(TOPICS.keys())


@app.get("/feed")
def feed(
    topics: str = Query("economy,technology"),
    lang: str = "en",
    country: str = "US",
    min_score: int = 5,
):
    lang = lang if lang in LANGS else "en"
    chosen = [t for t in topics.split(",") if t in TOPICS]
    key = f"feed:{lang}:{country}:{','.join(sorted(chosen))}"
    items = _get(key)
    if items is None:
        raw = collect(chosen, lang, country) or collect(chosen, lang, "US")  # fallback edition
        seen, unique = set(), []
        for it in raw:
            k = it["title"].lower()
            if k not in seen:
                seen.add(k)
                unique.append(it)
        items, ai_ok = score_items(unique[:40], lang)
        items.sort(key=lambda x: x["score"], reverse=True)
        _put(key, items, CACHE_TTL if ai_ok else RETRY_TTL)
    return [it for it in items if it["score"] >= min_score]


class ExplainRequest(BaseModel):
    title: str
    summary: str = ""
    source: str = ""
    lang: str = "en"
    mode: str = "search"  # "search" = dig deeper, "impact" = what happened in the world because of it


@app.post("/explain")
def explain(req: ExplainRequest):
    lang = req.lang if req.lang in LANGS else "en"
    extra = " markets OR oil OR reaction" if req.mode == "impact" else ""
    related = fetch_rss(gnews_url(req.title + extra, lang, "US"), "related", 8)
    sources = [{"title": r["title"], "source": r["source"], "url": r["url"]} for r in related]
    if not GEMINI_API_KEY:
        return {"text": "AI key not set on the server. Related reports are listed below.", "sources": sources}

    heads = "\n".join(f"- {r['title']} ({r['source']})" for r in related) or "(no related headlines found)"
    if req.mode == "impact":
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
        f"do not invent facts.\n\nStory: {req.title}\n{req.summary}\nSource: {req.source}\n\n"
        f"Related headlines:\n{heads}"
    )
    try:
        text = _gemini(prompt, as_json=False)
    except Exception as e:
        print("[ai] explain failed:", e)
        text = "The AI service is not reachable right now. Related reports are listed below."
    return {"text": text, "sources": sources}
