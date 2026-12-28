import json,sys,urllib.request,urllib.error,concurrent.futures as cf,xml.etree.ElementTree as ET,gzip
UA="Mozilla/5.0 (compatible; LectorRSS/0.1)"
class R(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,req,fp,code,msg,h,new):
        req.saltos=getattr(req,'saltos',[])+[new]
        n=super().redirect_request(req,fp,code,msg,h,new)
        if n: n.saltos=req.saltos
        self.s=req.saltos
        return n
def local(t): return t.split('}')[-1]
def ver(x):
    i,u=x; h=R(); h.s=[]
    op=urllib.request.build_opener(h)
    try:
        r=op.open(urllib.request.Request(u,headers={"User-Agent":UA,"Accept":"application/rss+xml, application/atom+xml, application/xml, text/xml","Accept-Encoding":"gzip"}),timeout=20)
        b=r.read(9_000_000)
        if r.headers.get("Content-Encoding")=="gzip": b=gzip.decompress(b)
        n=len(b)
        try: t=ET.fromstring(b.strip())
        except Exception as e: return f"{i}\t{u}\tNOXML {r.headers.get('Content-Type')} {n} {str(e)[:50]} saltos={h.s}"
        its=[e for e in t.iter() if local(e.tag) in("item","entry")]
        d={}
        if its:
            for c in its[0]:
                k=local(c.tag)
                if k in("title","link","pubDate","updated","published","date"): d.setdefault(k,(c.text or c.get("href") or "").strip()[:110])
        return f"{i}\t{u}\tOK {local(t.tag)} n={len(its)} {n//1024}KB {d} saltos={h.s}"
    except Exception as e: return f"{i}\t{u}\tERR {str(e)[:90]} saltos={h.s}"
L=[l.split() for l in open(sys.argv[1]) if l.strip()]
with cf.ThreadPoolExecutor(12) as ex:
    for o in ex.map(ver,L): print("@@",o,flush=True)
