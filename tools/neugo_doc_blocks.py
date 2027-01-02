import sys, json, re
from html.parser import HTMLParser

class P(HTMLParser):
    """Google Docs HTML export -> lesson blocks (h, p, table). Images and their credit lines are left out."""
    def __init__(s):
        super().__init__(); s.out=[]; s.buf=None; s.kind=None; s.lists=[]; s.table=None; s.row=None; s.cell=None
        s.skip=0; s.onlylink=True; s.hasimg=False; s.inlink=0
    def start(s,kind): s.buf=[]; s.kind=kind; s.onlylink=True; s.hasimg=False
    def handle_starttag(s,t,a):
        if t in('style','script','head'): s.skip+=1; return
        if t=='table': s.table=[]; return
        if t=='tr' and s.table is not None: s.row=[]; return
        if t in('td','th') and s.row is not None: s.cell=[]; return
        if t in('ul','ol'): s.lists.append([t,0]); return
        if t=='img': s.hasimg=True; return
        if t=='a': s.inlink+=1; return
        if t=='br' and s.buf is not None: s.buf.append(' '); return
        if s.cell is not None: return
        if re.fullmatch(r'h[1-6]',t): s.start(t)
        elif t=='p': s.start('p')
        elif t=='li':
            s.start('li')
            if s.lists: s.lists[-1][1]+=1
    def handle_endtag(s,t):
        if t in('style','script','head'): s.skip-=1; return
        if t=='a': s.inlink-=1; return
        if t in('td','th') and s.cell is not None:
            s.row.append(clean(''.join(s.cell))); s.cell=None; return
        if t=='tr' and s.row is not None:
            if any(s.row): s.table.append(s.row)
            s.row=None; return
        if t=='table' and s.table is not None:
            rows=s.table; s.table=None
            if len(rows)>1:
                n=len(rows[0]); body=[r+['']*(n-len(r)) for r in rows[1:]]
                s.out.append({'t':'table','head':rows[0],'cols':[[r[i] for r in body] for i in range(n)]})   # kept by column
            return
        if t in('ul','ol'):
            if s.lists: s.lists.pop()
            return
        if s.cell is not None or s.buf is None: return
        if t==s.kind or (s.kind=='li' and t=='li'):
            v=clean(''.join(s.buf)); kind=s.kind; s.buf=None; s.kind=None
            if not v or s.hasimg or re.fullmatch(r'[_\-—– ]+',v): return
            if kind=='p' and s.onlylink: return            # a bare link line: picture credit or outside link
            if kind=='p' and re.fullmatch(r'[\w-]+(\.[\w-]+)+',v): return   # bare site name under a picture
            if kind.startswith('h'): s.out.append({'t':'h','v':v,'big':kind in('h1','h2')})
            elif kind=='li':
                depth=max(0,len(s.lists)-1); l=s.lists[-1] if s.lists else ['ul',0]
                mark=f'{l[1]}.' if l[0]=='ol' else '•'
                s.out.append({'t':'p','v':'   '*depth+f'{mark} {v}'})
            else: s.out.append({'t':'p','v':v})
    def handle_data(s,d):
        if s.skip: return
        if s.cell is not None: s.cell.append(d)
        elif s.buf is not None:
            s.buf.append(d)
            if d.strip() and not s.inlink: s.onlylink=False

def clean(v): return re.sub(r'\s+',' ',re.sub('[\U0001F000-\U0001FAFF\u2600-\u27BF\uFE0F]','',v.replace('\ufeff','').replace('\xa0',' '))).strip()
def blocks(path):
    p=P(); p.feed(open(path,encoding='utf-8').read()); return p.out
if __name__=='__main__':
    for b in blocks(sys.argv[1]):
        print(json.dumps(b,ensure_ascii=False)[:170])
