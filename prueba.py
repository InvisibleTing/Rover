import json,re,subprocess,sys,urllib.request,urllib.error,http.cookiejar,gzip,yt_dlp
U="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
from curl_cffi import requests as R
def page(i):
    s=R.Session(impersonate="chrome"); h=s.get(f"https://www.tiktok.com/@_/video/{i}").text
    m=re.search(r'id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>',h,re.S)
    d=json.loads(m[1])["__DEFAULT_SCOPE__"] if m else {}
    it=(d.get("webapp.video-detail") or {}).get("itemInfo",{}).get("itemStruct")
    print(i,"pagina",len(h),"cookies",list(s.cookies.get_dict()),"video",bool(it)); return it,s.cookies.get_dict()
def try_(n,url,ck):
    r=urllib.request.Request(url,headers={"User-Agent":U,"Referer":"https://www.tiktok.com/","Range":"bytes=0-99","Cookie":ck})
    try: print("  ",n,urllib.request.urlopen(r,timeout=20).status)
    except urllib.error.HTTPError as e: print("  ",n,e.code)
    except Exception as e: print("  ",n,e)
for i in("7722125625628151062","7720846746313608449"):
    it,ck=page(i); _,old=page(i)
    if not it: continue
    v=it["video"]; urls=[v.get("playAddr")]+[a for b in v.get("bitrateInfo",[])[:1] for a in b["PlayAddr"]["UrlList"]]
    t=ck.get("tt_chain_token"); o=old.get("tt_chain_token"); print("  tokens distintos",t!=o)
    for u in filter(None,urls):
        print(" ",u[:60],"tk=" in u)
        try_("todas",u,"; ".join(f"{a}={b}" for a,b in ck.items()))
        try_("sin cookie",u,"x=1"); try_("solo la buena",u,f"tt_chain_token={t}")
        try_("solo la vieja",u,f"tt_chain_token={o}")
        try_("buena+vieja",u,f"tt_chain_token={t}; tt_chain_token={o}"); try_("vieja+buena",u,f"tt_chain_token={o}; tt_chain_token={t}")
    # lo mismo que hace Rover: info-json + --cookies con la vieja
    ex=__import__("time").time()+9e5
    open("c.txt","w").write(f"# Netscape HTTP Cookie File\n.tiktok.com\tTRUE\t/\tTRUE\t{int(ex)}\ttt_chain_token\t{o}\n")
    H={"User-Agent":U,"Referer":"https://www.tiktok.com/","Cookie":"; ".join(f"{a}={b}" for a,b in ck.items())}
    json.dump({"id":i,"title":"t","extractor":"TikTok","extractor_key":"TikTok","webpage_url":"https://www.tiktok.com/@_/video/"+i,"formats":[{"format_id":"a","url":urls[0] or urls[1],"ext":"mp4","protocol":"https","vcodec":"h264","acodec":"aac","http_headers":H}]},open("i.json","w"))
    for n,x in(("CON --cookies",["--cookies","c.txt"]),("SIN --cookies",[])):
        r=subprocess.run([sys.executable,"-m","yt_dlp","--load-info-json","i.json","-o",n[:3]+i+".mp4",*x],capture_output=True,text=True); print("  yt-dlp",n,"->",r.returncode,(r.stderr.strip().splitlines() or [""])[-1][:120])
