import time, urllib.request
from concurrent.futures import ThreadPoolExecutor
B="http://127.0.0.1:8787"
def get(p):
    try: return urllib.request.urlopen(B+p, timeout=20).read().decode()
    except Exception as e: return "ERR"
def run(n=600, workers=8, batch=150, clear=False):
    if clear: get("/clear")
    urls=["/color?c=333333&width=2&alpha=200"]
    for i in range(n):
        x=200+(i%40)*6; y=200+(i//40)*6
        urls.append("/stroke?pts=%d,%d;%d,%d"%(x,y,x+5,y+5))
    t0=time.time()
    for i in range(0,len(urls),batch):
        chunk=urls[i:i+batch]
        with ThreadPoolExecutor(max_workers=workers) as ex:
            list(ex.map(get,chunk))
    dt=time.time()-t0
    print("n=%d workers=%d batch=%d  用时 %.2fs  %.0f req/s  现在笔画 %s"%(
        n,workers,batch,dt,len(urls)/dt, get("/state")[:80]))
if __name__=="__main__":
    run(600,8,150)
    run(600,16,150)
    run(600,16,400)
