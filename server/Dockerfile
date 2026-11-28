FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /srv/hermes-remark
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt \
    && addgroup --system remark && adduser --system --ingroup remark remark
COPY --chown=remark:remark app ./app
COPY --chown=remark:remark run.sh README.md ./
RUN chmod 0755 run.sh
USER remark
EXPOSE 9443
ENTRYPOINT ["./run.sh"]
