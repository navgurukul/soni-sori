"""Bring the lessons' outside material into the app: the four Google Docs become lesson text,
and a link to one YouTube video becomes a video shown in the page."""
import json, re, sys, copy
sys.path.insert(0, sys.argv[2])
from neugo_doc_blocks import blocks as doc_blocks
path, docs_dir = sys.argv[1], sys.argv[3]
d = json.load(open(path, encoding='utf-8'))
course = next(c for c in d['courses'] if c['id'] == 'neugo')
DOC = re.compile(r'docs\.google\.com/document/d/([\w-]+)')
VID = re.compile(r'(?:youtu\.be/|youtube\.com/watch\?v=|youtube\.com/embed/)([\w-]{11})(?:[?&#]|$)')
stats = {'docs_inlined': 0, 'guide_pages': 0, 'videos': 0, 'left': []}

def guide(doc_id):
    b = doc_blocks(f'{docs_dir}/{doc_id}.html')
    title = b[0]['v'] if b and b[0]['t'] == 'h' else 'Guide'
    return title, (b[1:] if b and b[0]['t'] == 'h' else b)

def fix_chapter(ch):
    pages = []
    for p in ch['pages']:
        out, after = [], []
        for b in p.get('blocks', []):
            links = b.get('links', [])
            doc = next((DOC.search(l['url']) for l in links if DOC.search(l['url'])), None)
            vid = next((VID.search(l['url']) for l in links if VID.search(l['url'])), None)
            if doc:
                title, body = guide(doc.group(1))
                if p.get('task'):
                    # The assignment brief is read in the assessment page itself.
                    out += [dict(x, big=False) if x['t'] == 'h' else x for x in [{'t': 'h', 'v': title}] + body]
                    stats['docs_inlined'] += 1
                else:
                    after.append({'id': p['id'] + '-guide', 'type': 'lesson', 'title': title, 'blocks': body})
                    stats['guide_pages'] += 1
                continue
            if vid and len(links) == 1:
                nb = {k: v for k, v in b.items() if k != 'links'}
                out += [nb, {'t': 'video', 'id': vid.group(1)}]
                stats['videos'] += 1
                continue
            for l in links: stats['left'].append(l['url'])
            out.append(b)
        # A heading left with nothing under it goes too.
        kept = [b for i, b in enumerate(out) if not (b['t'] == 'h' and (i + 1 == len(out) or out[i + 1]['t'] == 'h') and after)]
        p = dict(p, blocks=kept if after else out)
        pages += [p] + after
    return dict(ch, pages=pages)

course['chapters'] = [fix_chapter(c) for c in course['chapters']]
course['translations'] = {k: [fix_chapter(c) for c in v] for k, v in course.get('translations', {}).items()}
json.dump(d, open(path, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
import collections
print({k: v for k, v in stats.items() if k != 'left'})
print(collections.Counter(re.sub(r'https?://([^/]+)(/results|/playlist)?.*', r'\1\2', u) for u in stats['left']))
