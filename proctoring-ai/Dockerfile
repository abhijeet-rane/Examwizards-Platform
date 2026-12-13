FROM python:3.11-slim

WORKDIR /app

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    OMP_NUM_THREADS=2 \
    MKL_NUM_THREADS=2 \
    ORT_INTRA_OP_NUM_THREADS=2 \
    MALLOC_ARENA_MAX=2 \
    INSIGHTFACE_HOME=/app/models/insightface \
    YOLO_CONFIG_DIR=/app/models/ultralytics \
    HF_HOME=/app/models/hf \
    PORT=8090

RUN apt-get update && apt-get install -y --no-install-recommends \
    build-essential \
    ffmpeg \
    libgl1 \
    libglib2.0-0 \
    && rm -rf /var/lib/apt/lists/*

COPY requirements.txt .
RUN pip install --no-cache-dir --upgrade pip && \
    pip install --no-cache-dir torch torchvision --index-url https://download.pytorch.org/whl/cpu && \
    pip install --no-cache-dir -r requirements.txt

COPY app ./app

RUN mkdir -p /app/models/insightface /app/models/ultralytics /app/models/hf /app/evidence_store && \
    chmod +x /app && \
    python -c "import os; from insightface.app import FaceAnalysis; fa = FaceAnalysis(name='buffalo_s', root=os.environ['INSIGHTFACE_HOME'], providers=['CPUExecutionProvider']); fa.prepare(ctx_id=-1, det_size=(320, 320)); from ultralytics import YOLO; YOLO('yolov8n.pt'); from faster_whisper import WhisperModel; WhisperModel('tiny.en', device='cpu', compute_type='int8', cpu_threads=2); print('PRETRAINED_MODELS_CACHED')"

EXPOSE 8090

HEALTHCHECK --interval=30s --timeout=5s --start-period=15s --retries=3 \
  CMD python -c "import os, urllib.request; urllib.request.urlopen(f'http://127.0.0.1:{os.getenv(\"PORT\", \"8090\")}/health').read()"

CMD ["sh", "-c", "uvicorn app.main:app --host 0.0.0.0 --port ${PORT:-8090} --workers 1"]
