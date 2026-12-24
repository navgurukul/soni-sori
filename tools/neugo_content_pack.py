#!/usr/bin/env python3
"""Builds app/src/main/assets/neugo/content.json, the course content the NeuGo screens read.

Input: one file per Meraki chapter, as Sansaar's `courses/{id}/content/slug` returns it
(a folder of course-<id>.json). Output: courses > chapters > pages, in the same shape the
new NeuGo backend will serve later, so the app's reader does not change when the source does.

Ids are stable: a chapter is "c<Sansaar course id>", a page is "s<Sansaar slug id>".
Learners' saved progress uses these ids, so never renumber them.

Courses already in content.json that are not listed in COURSES below (the NeuGo courses) are
kept untouched, so running this again does not remove them.

Usage: python3 tools/neugo_content_pack.py <folder with course-*.json>
"""
import html
import json
import os
import re
import sys

COURSES = [
    {"id": "python", "name": "Python", "kind": "lessons", "try": "python",
     "chapters": [87, 89, 17, 8, 10, 11, 88, 86, 21]},
    {"id": "typing", "name": "Typing", "kind": "lessons", "try": "typing",
     "chapters": [20, 93, 9, 19]},
    # Courses that live in another NavGurukul app: opening one opens that app.
    {"id": "grammar-power", "name": "Grammar Power", "kind": "app", "package": "org.navgurukul.grammarpower"},
    {"id": "word-power", "name": "Word Power", "kind": "app", "package": "org.navgurukul.wordpower"},
]

TAG = re.compile(r"</?(b|i|u|strong|em|span|a|p|div|font)\b[^>]*>", re.I)
KEY_WORDS = {"space": " ", "spacebar": " ", "dot": ".", "comma": ",", "fslash": "/"}


def text(v):
    """Lesson prose: tags out, entities decoded, spaces tidied."""
    v = re.sub(r"<br\s*/?>", "\n", v or "", flags=re.I)
    v = html.unescape(TAG.sub("", v))
    v = v.replace("\u00a0", " ")
    return re.sub(r"[ \t]+", " ", v).strip()


def prose(v):
    """Paragraph text. Sansaar's copy lost the spaces around words that were bold
    ("theVARIABLEand", "thekeyboard", "j.Position"); put back the ones that are certain."""
    v = text(v)
    v = re.sub(r"(?<=[a-z])(?=[A-Z]{3,}\b|[A-Z]{3,}[a-z]{2})", " ", v)
    v = re.sub(r"(?<=[A-Z]{3})(?=[a-z]{2})", " ", v)
    v = re.sub(r"(?<=[a-z])\.(?=[A-Z][a-z])", ". ", v)
    v = re.sub(r"(?<=[a-z])(?=keyboard\b)", " ", v)
    return v


def linked(v):
    """Paragraph text plus its links, each as where it starts and ends in the text and its address."""
    hrefs = []

    def mark(m):
        hrefs.append(html.unescape(m.group(2)))
        return "\x01" + m.group(3) + "\x02"

    v = re.sub(r"<a\b[^>]*?href\s*=\s*([\"'])(.*?)\1[^>]*>(.*?)</a>", mark, v or "", flags=re.I | re.S)
    v = prose(v)
    links, out, i, after = [], "", 0, False
    for ch in v:
        if ch == "\x01":
            # Sansaar's copy lost the spaces around links too ("about thecaseshere").
            if out[-1:].isalnum():
                out += " "
            start = len(out)
        elif ch == "\x02":
            if len(out) > start and hrefs[i].startswith("http"):
                links.append({"s": start, "e": len(out), "url": hrefs[i]})
            i += 1
            after = True
        else:
            if after and ch.isalnum():
                out += " "
            after = False
            out += ch
    return out, links


def code(v):
    """Code keeps its spaces and its < and >; only the line breaks are turned back into lines."""
    v = re.sub(r"<br\s*/?>", "\n", v or "", flags=re.I)
    return html.unescape(v).replace("\u00a0", " ").rstrip()


def chapter_name(name):
    return re.sub(r"\s*\((Using Python|Typing|TG)\)\s*$", "", name).strip()


def typing_keys(name):
    """'keys_space_bar_with_f_j' -> ' fj': the keys a typing lesson drills."""
    out = []
    for tok in name.split("_")[1:]:
        if tok in ("with", "bar"):
            continue
        ch = KEY_WORDS.get(tok, tok if len(tok) == 1 else None)
        if ch and ch not in out:
            out.append(ch)
    return "".join(out)


def blocks(content):
    out = []
    for b in content:
        c = b.get("component")
        if c == "header":
            v = text(b.get("value"))
            if v:
                out.append({"t": "h", "v": v, "big": b.get("variant") in (1, 2)})
        elif c == "text":
            v, links = linked(b.get("value"))
            if v:
                out.append(dict({"t": "p", "v": v}, **({"links": links} if links else {})))
        elif c == "code":
            v = code(b.get("value"))
            if v:
                out.append({"t": "code", "lang": b.get("type") or "", "v": v})
        elif c == "image":
            if b.get("value"):
                out.append({"t": "img", "url": b["value"], "alt": text(b.get("alt"))})
        elif c == "youtube":
            if b.get("value"):
                out.append({"t": "video", "id": b["value"]})
        elif c == "table":
            cols = b.get("value") or []
            out.append({"t": "table", "head": [text(x.get("header")) for x in cols],
                        "cols": [[text(str(i)) for i in x.get("items", [])] for x in cols]})
        else:
            raise SystemExit("unknown lesson block: %r" % c)
    return out


def lesson(e, kind):
    bl = blocks(e["content"])
    title = next((b["v"] for b in bl if b["t"] == "h"), None) or e["name"]
    if bl and bl[0]["t"] == "h" and bl[0]["v"] == title:
        bl = bl[1:]
    page = {"id": "s%s" % e["slug_id"], "type": "lesson", "title": title.rstrip(" :-"), "blocks": bl}
    if kind == "typing":
        page["keys"] = typing_keys(e["name"])
        if not page["keys"]:
            raise SystemExit("no keys in typing lesson %s" % e["name"])
        # Sansaar's own titles are wrong for many typing lessons (most say "f and j"), so name the keys.
        page["title"] = "Keys " + " ".join("space" if k == " " else k for k in page["keys"])
    return page


def quiz(e):
    q = {"id": "s%s" % e["slug_id"], "type": "quiz"}
    for b in e["content"]:
        c = b.get("component")
        if c == "questionExpression":
            q["q"] = text(b.get("value"))
        elif c == "questionCode":
            q["code"] = code(b.get("value"))
        elif c == "options":
            q["options"] = [{"id": o["id"], "v": text(str(o["value"]))} for o in b["value"]]
        elif c == "solution":
            q["correct"] = [o["value"] for o in b["correct_options_value"]]
        elif c == "output":
            # The first two lines are "That's right / Let's see why"; the app says those itself.
            why = [text(x.get("value")) for x in b["value"].get("correct", []) if x.get("component") == "text"]
            q["why"] = "\n".join(w for w in why if w)
        else:
            raise SystemExit("unknown quiz block: %r" % c)
    ids = {o["id"] for o in q["options"]}
    if not q.get("q") or len(q["correct"]) != 1 or q["correct"][0] not in ids:
        raise SystemExit("quiz %s is not a one-answer question" % q["id"])
    return q


def main(src, dst):
    courses = []
    for c in COURSES:
        out = {k: c[k] for k in ("id", "name", "kind") if k in c}
        if c["kind"] == "app":
            out["package"] = c["package"]
            courses.append(out)
            continue
        out["try"] = c["try"]
        out["chapters"] = []
        for cid in c["chapters"]:
            d = json.load(open(os.path.join(src, "course-%d.json" % cid)))["course"]
            pages = [lesson(e, c["try"]) if e["content_type"] == "exercise" else quiz(e) for e in d["course_content"]]
            out["chapters"].append({"id": "c%d" % cid, "name": chapter_name(d["name"]), "pages": pages})
        courses.append(out)
    # Courses in the file that this tool does not build (the NeuGo courses, added by hand with
    # their translations) are kept as they are, after the ones built here.
    version = 1
    if os.path.exists(dst):
        old = json.load(open(dst))
        version = old.get("version", 1)
        built = {c["id"] for c in courses}
        kept = [c for c in old.get("courses", []) if c["id"] not in built]
        courses += kept
        for c in kept:
            print("kept as it is:", c["id"])
    ids = [p["id"] for c in courses for ch in c.get("chapters", []) for p in ch["pages"]]
    if len(ids) != len(set(ids)):
        raise SystemExit("page ids repeat")
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    json.dump({"version": version, "courses": courses}, open(dst, "w"), ensure_ascii=False, separators=(",", ":"))
    for c in courses:
        chs = c.get("chapters", [])
        print(c["id"], len(chs), "chapters", sum(len(ch["pages"]) for ch in chs), "pages")
    print(dst, os.path.getsize(dst), "bytes")


if __name__ == "__main__":
    here = os.path.dirname(os.path.abspath(__file__))
    main(sys.argv[1], os.path.join(here, "..", "app", "src", "main", "assets", "neugo", "content.json"))
