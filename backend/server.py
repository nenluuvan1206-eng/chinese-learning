"""Local-first service foundation. No remote video downloads enabled."""
import os
import secrets
from fastapi import FastAPI, Depends, HTTPException
from fastapi.security import HTTPBasic, HTTPBasicCredentials
from fastapi.middleware.cors import CORSMiddleware

app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
app.add_middleware(CORSMiddleware, allow_origins=["https://nenluuvan1206-eng.github.io"], allow_methods=["GET"], allow_headers=["Authorization"])
security = HTTPBasic()
def admin(credentials: HTTPBasicCredentials = Depends(security)):
    password = os.environ.get("CHINESE_ADMIN_PASSWORD", "")
    if len(password) < 24:
        raise HTTPException(503, "Admin not configured")
    valid_user = secrets.compare_digest(credentials.username.encode(), b"admin")
    valid_password = secrets.compare_digest(credentials.password.encode(), password.encode())
    if not (valid_user and valid_password):
        raise HTTPException(401, "Unauthorized", headers={"WWW-Authenticate": "Basic"})
    return True

@app.get("/health")
def health():
    return {"service": "chinese-learning", "video_processing": False}

@app.get("/admin/status")
def admin_status(authorized: bool = Depends(admin)):
    return {"role": "admin", "video_processing": False}
