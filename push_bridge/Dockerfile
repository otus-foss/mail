FROM python:3.15.3-slim@sha256:0f67aa500f18586fe4e9bb124c4431661e28e5254fddab76027fc8b8fc751b8a
WORKDIR /app
COPY push_bridge/requirements.txt .
RUN pip install --no-cache-dir --no-deps -r requirements.txt && pip check
COPY push_bridge /app/push_bridge
RUN useradd --uid 10001 --create-home otus && mkdir /data && chown otus /data
USER otus
EXPOSE 8080
CMD ["gunicorn", "--bind", "0.0.0.0:8080", "--workers", "2", "--threads", "4", "--timeout", "30", "push_bridge.server:application"]
