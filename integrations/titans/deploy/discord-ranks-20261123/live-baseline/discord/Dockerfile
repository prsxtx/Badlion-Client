FROM python:3.12-slim-bookworm
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /app
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY --chown=1000:1000 bot.py rank_command.py rank_service.py monitor.py community_commands.py community-extension-config.json premium_commands.py ./
RUN mkdir /app/monitor && chown 1000:1000 /app/monitor
USER 1000:1000
CMD ["python", "bot.py"]
