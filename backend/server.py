import os, secrets, tempfile, threading, re
from pathlib import Path
from fastapi import FastAPI, File, Form, UploadFile, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
app=FastAPI()
app.add_middleware(CORSMiddleware,allow_origins=["https://nenluuvan1206-eng.github.io"],allow_methods=["GET","POST"],allow_headers=["Authorization"])
lock=threading.Lock()
models=None
def auth(value, env):
    token=os.getenv(env,"")
    if len(token)<24 or not secrets.compare_digest(value or "", "Bearer "+token):
        raise HTTPException(401,"Unauthorized")
@app.get("/health")
def health():
    return {"service":"chinese-learning","video_processing":True}
@app.get("/admin/status")
def admin(authorization:str=Header("")):
    auth(authorization,"CHINESE_ADMIN_PASSWORD")
    return {"busy":lock.locked()}
@app.post("/video")
def video(url:str=Form(""),file:UploadFile|None=File(None),authorization:str=Header("")):
    auth(authorization,"CHINESE_VIDEO_TOKEN")
    if not lock.acquire(False): raise HTTPException(429,"Busy")
    try:
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/"input"
            if file:
                total=0
                with path.open("wb") as f:
                    while chunk:=file.file.read(1024*1024):
                        total+=len(chunk)
                        if total>100*1024*1024: raise HTTPException(413,"File too large")
                        f.write(chunk)
            else:
                if not re.fullmatch(r"https://www\.youtube\.com/watch\?v=[\w-]{11}",url): raise HTTPException(400,"Invalid URL")
                import yt_dlp
                with yt_dlp.YoutubeDL({"format":"bestaudio/best","outtmpl":str(path),"noplaylist":True,"max_filesize":100*1024*1024,"socket_timeout":20,"match_filter":lambda info,**kw: "Duration exceeds 10 minutes" if (info.get("duration") or 0)>600 else None}) as y:
                    y.download([url])
            import av
            with av.open(str(path)) as media:
                if not media.duration or media.duration/1000000>600: raise HTTPException(400,"Maximum 10 minutes")
            global models
            if models is None:
                from faster_whisper import WhisperModel
                from transformers import pipeline
                models=(WhisperModel("small",device="cpu",compute_type="int8"),pipeline("translation",model="facebook/nllb-200-distilled-600M",device=-1))
            from pypinyin import pinyin, Style
            segments,_=models[0].transcribe(str(path),language="zh",vad_filter=True)
            rows=[]
            for seg in segments:
                zh=seg.text.strip()
                if not zh: continue
                vi=models[1](zh,src_lang="zho_Hans",tgt_lang="vie_Latn",max_length=256)[0]["translation_text"]
                rows.append({"start":seg.start,"end":seg.end,"zh":zh,"py":" ".join(x[0] for x in pinyin(zh,style=Style.TONE)),"vi":vi})
            return {"rows":rows}
    except HTTPException: raise
    except Exception: raise HTTPException(422,"Video processing failed")
    finally: lock.release()
