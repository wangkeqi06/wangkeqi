FROM eclipse-temurin:17-jre-jammy

LABEL org.opencontainers.image.title="qilin-shop-gateway"
LABEL org.opencontainers.image.description="Spring Cloud Gateway for the qilin shop microservices"

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --home-dir /app --shell /usr/sbin/nologin app

WORKDIR /app
COPY --chown=app:app target/gateway-*.jar /app/app.jar

ENV JAVA_OPTS="-Xms128m -Xmx384m -XX:+UseG1GC -Dfile.encoding=UTF-8"

USER app
EXPOSE 8080
STOPSIGNAL SIGTERM

HEALTHCHECK --interval=15s --timeout=5s --start-period=45s --retries=5 \
    CMD curl -fsS http://127.0.0.1:8080/actuator/health | grep -q '"status":"UP"'

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
