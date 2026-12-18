FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    AURA_ENV=production \
    AURA_DATABASE_PATH=/data/aura.db \
    AURA_DATA_DIR=/app/data

WORKDIR /app/backend
COPY backend/requirements.txt ./requirements.txt
RUN pip install --no-cache-dir -r requirements.txt
COPY backend/ ./
COPY data/ /app/data/

RUN useradd --create-home --uid 10001 aura && mkdir -p /data && chown -R aura:aura /data /app
USER aura

EXPOSE 8000
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
