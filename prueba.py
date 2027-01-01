import re,json,subprocess,urllib.request,http.cookiejar
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
for vid in ("7725519875988376884","7722125625628151062","7720846746313608449"):
    print("=====",vid)
    try:
        subprocess.run(["curl","-sL","-c","c.txt","-A",UA,"-H","Accept-Language: es-419","-o","p.html",f"https://www.tiktok.com/@_/video/{vid}"])
        h=open("p.html",errors="ignore").read(); m=re.search(r'id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>',h,re.S)
        if not m: print("sin datos",len(h)); continue
        sc=json.loads(m[1])["__DEFAULT_SCOPE__"]; it=sc.get("webapp.video-detail",{}).get("itemInfo",{}).get("itemStruct")
        if not it: print("sin item",list(sc)); continue
        v=it["video"]; print("claves",list(v)); print({k:(x if not isinstance(x,(list,dict)) else '...') for k,x in v.items() if k not in('bitrateInfo','subtitleInfos','shareCover','zoomCover') and 'over' not in k and 'Addr' not in k})
        for k in v:
            if 'udio' in k or 'volume' in k.lower(): print(k,json.dumps(v[k])[:1500])
        print("music",{k:(str(x)[:140]) for k,x in it.get("music",{}).items() if k in("id","title","playUrl","duration","original","authorName")})
        ck="; ".join(f"{a[5]}={a[6]}" for a in (l.rstrip("\n").replace("#HttpOnly_","").split("\t") for l in open("c.txt")) if len(a)==7)
        def probe(n,u):
            r=subprocess.run(["curl","-sL","-r","0-1500000","-A",UA,"-e","https://www.tiktok.com/","-H","Cookie: "+ck,"-o","x.mp4","-w","%{http_code} %{content_type}",u],capture_output=True,text=True).stdout
            s=subprocess.run("ffprobe -v error -show_entries stream=codec_type,codec_name,width,height,bit_rate -of csv=p=0 x.mp4",shell=True,capture_output=True,text=True).stdout.replace("\n"," | ")
            print("  ",n,r,"->",s)
        for b in v.get("bitrateInfo",[]):
            print(" ",{k:(x if not isinstance(x,dict) else {kk:vv for kk,vv in x.items() if kk!='UrlList'}) for k,x in b.items()})
            for u in b["PlayAddr"]["UrlList"]: probe(re.sub(r'https://([^/]+)/.*',r'\1',u),u)
        for k in("playAddr","downloadAddr"):
            if v.get(k): probe(k,v[k])
    except Exception as e: print("ERR",repr(e))
