# Máy chủ HYBRID AI — nền tảng bảo mật
Chưa có xử lý video từ xa. Không mở máy chủ ra Internet ở giai đoạn này.
Cài Python 3.11+, chạy trong thư mục backend:
```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
$env:CHINESE_ADMIN_PASSWORD = (.\.venv\Scripts\python.exe -c "import secrets; print(secrets.token_urlsafe(32))")
.\.venv\Scripts\python.exe -m uvicorn server:app --host 127.0.0.1 --port 8765
```
Mật khẩu chỉ tồn tại trong môi trường PowerShell hiện tại. Không đưa mật khẩu vào GitHub.
GET /health công khai chỉ báo trạng thái. GET /admin/status yêu cầu Basic auth, tài khoản admin và mật khẩu môi trường. Không có quyền quản trị từ frontend. Khi triển khai từ xa cần HTTPS, xác thực bổ sung, giới hạn tốc độ và kiểm thử bảo mật trước khi mở truy cập.
