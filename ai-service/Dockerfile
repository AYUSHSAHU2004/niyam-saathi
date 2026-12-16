FROM python:3.11-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt && useradd --system app && mkdir /models && chown app /models
COPY app app
# "corpus" is the /corpus folder of the project. docker-compose.yml passes it in.
COPY --from=corpus manifest.json /app/corpus/manifest.json
COPY --from=corpus text /app/corpus/text
COPY --from=rules fields.yaml rules.yaml /app/rules/
ENV CORPUS_DIR=/app/corpus MODEL_CACHE=/models RULES_DIR=/app/rules
USER app
EXPOSE 8000
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
