# Video Translation — Whisper SRT

A simple web app to upload an audio/video file and generate timed **English SRT subtitles** using OpenAI Whisper.

## MVP
- Upload audio or video files from phone or desktop
- English is the default target language
- Detect spoken language automatically
- Generate downloadable `.srt` with timestamps
- Runs on a server (recommended); processing is not done on the mobile device

## Requirements
- Python 3.10+
- FFmpeg installed and available on PATH
- PyTorch + Whisper (CPU works, GPU recommended)

## Run locally
```bash
python -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn app:app --host 0.0.0.0 --port 8000
```
Open http://localhost:8000

Whisper downloads the selected model on first run. Set `WHISPER_MODEL` (default `small`) to `medium` for improved accuracy, at the cost of memory and speed. Whisper's built-in speech translation targets English. The `turbo` model is not suitable for Whisper translation task.


## Docker
```bash
docker compose up --build
```
Supported formats depend on FFmpeg, including MP4, MKV, MOV, WEBM, MP3, WAV, M4A, OGG, FLAC, AVI, and any supported format.

## Limits / security
- Upload limit defaults to 500 MB (`MAX_UPLOAD_MB`).
- Uploaded temporary media is deleted after processing.
- Do not expose this service publicly without adding authentication, rate limiting, and storage controls.

## License
MIT
