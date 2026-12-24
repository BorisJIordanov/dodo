# The invented cars of one parking.
FROM python:3.13-alpine
RUN adduser -D simulator
COPY simulator.py /simulator/
COPY parkings /simulator/parkings
USER simulator
ENV PYTHONUNBUFFERED=1
EXPOSE 8000
HEALTHCHECK --interval=5s --timeout=3s --start-period=10s CMD wget -qO /dev/null http://127.0.0.1:8000/state
CMD ["python", "/simulator/simulator.py"]
