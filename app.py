import os
import tempfile
import threading
from pathlib import Path
from typing import Optional


import whisper
from fastapi import FastAPI, File, HTTPException, UploadFile
from fastapi.responses import FileResponse, HTMLResponse
from fastapi.staticfiles import StaticFiles


APP_DIR = Path(__file__).resolve().parent
MAX_UPLOAD_MB = int(os.getenv("MAX_UPLOAD_MB", "500"))
WHISPER_MODEL = os.getenv("WHISPER_MODEL", "small")
ALLOWED_EXTENSIONS = {".mp4", ".mkv", ".mov", ".webm", ".avi", ".m4v", ".mp3", ".wav", ".m4a", ".aac", ".ogg", ".flac", ".wma"}
MODEL_LOCK = threading.Lock()
_model = None
app = FastAPI(title="Video Translation — English SRT", version="0.1.0")
app.mount("/static", StaticFiles(directory=str(APP_DIR / "static")), name="static")


def get_model():
    global _model
    if _model is None:
        with MODEL_LOCK:
            if _model is None:
                _model = whisper.load_model(WHISPER_MODEL)
    return _model



def to_srt_timestamp(seconds: float) -> str:
    milliseconds = max(0, round(seconds * 1000))
    hours, rem = divmod(milliseconds, 3_600_000)
    minutes, rem = divmod(rem, 60_000)
    secs, ms = divmod(rem, 1000)
    return f"{hours:02}:{minutes:02}:{secs:02},{ms:03}"


def make_srt(segments) -> str:
    lines = []
    for i, seg in enumerate(segments, start=1):
        text = (seg.get("text") or "").strip()
        if not text:
            continue
        lines.extend([str(i), f"{to_srt_timestamp(seg.get('start', 0))} --> {to_srt_timestamp(seg.get('end', 0))}", text, ""])
    return "\n".join(lines).strip() + "\n"


@app.get("/", response_class=HTMLResponse)
def home():
    return (APP_DIR / "templates" / "index.html").read_text(encoding="utf-8")


@app.get("/health")
def health():
    return {"status": "ok", "model": WHISPER_MODEL}


@app.post("/api/extract")
async def extract_srt(file: UploadFile = File(...), target_language: str = "en"):
    if target_language.lower() not in ("en", "english"):
        raise HTTPException(status_code=400, detail="The first version currently supports English subtitles only.")
    original_name = Path(file.filename or "media").name
    ext = Path(original_name).suffix.lower()
    if ext not in ALLOWED_EXTENSIONS:
        raise HTTPException(status_code=400, detail="Unsupported file type. Choose a video or audio file.")
    tmp_input: Optional[Path] = None
    try:
        with tempfile.NamedTemporaryFile(delete=False, suffix=ext, dir="/tmp") as temp:
            tmp_input = Path(temp.name)
            total_bytes = 0
            while chunk := await file.read(1024 * 1024):
                total_bytes += len(chunk)
                if total_bytes > MAX_UPLOAD_MB * 1024 * 1024:
                    raise HTTPException(status_code=413, detail=f"File exceeds {MAX_UPLOAD_MB} MB limit.")
                temp.write(chunk)
        if total_bytes == 0:
            raise HTTPException(status_code=400, detail="The selected file is empty.")
        result = get_model().transcribe(str(tmp_input), task="translate", fp16=False, verbose=False)
        srt_text = make_srt(result.get("segments", []))
        if not srt_text.strip():
            raise HTTPException(status_code=422, detail="No speech was detected in this file.")
        output_fd, output_name = tempfile.mkstemp(prefix="subtitle_", suffix=".srt", dir="/tmp")
        os.close(output_fd)
        output_path = Path(output_name)
        output_path.write_text(srt_text, encoding="utf-8-sig")
        safe_stem = Path(original_name).stem or "subtitle"
        return FileResponse(output_path, media_type="application/x-subrip", filename=f"{safe_stem}.en.srt")
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Subtitle extraction failed: {exc}") from exc
    finally:
        await file.close()
        if tmp_input and tmp_input.exists():
            tmp_input.unlink(missing_ok=True)
