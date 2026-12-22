FROM eclipse-temurin:21-jre-jammy AS runtime
FROM postgres:17-bookworm
COPY --from=runtime /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk PATH=/opt/java/openjdk/bin:$PATH
RUN apt-get update && apt-get install -y --no-install-recommends curl fontconfig fonts-dejavu-core \
 && rm -rf /var/lib/apt/lists/* && groupadd -g 10001 lumina \
 && useradd -u 10001 -g lumina --no-create-home lumina \
 && mkdir -p /data/rdf /data/repository /data/backups && chown -R 10001:10001 /data
WORKDIR /app
# El iniciador de Linux crea el JAR local con permisos privados (0600).
# En la imagen lo lee el grupo de Lúmina, sin dar escritura al servidor.
COPY --chown=0:10001 --chmod=0440 dist/lumina-integral.jar /app/app.jar
USER 10001:10001
RUN test -s /app/app.jar && test -r /app/app.jar && test ! -w /app/app.jar
EXPOSE 8080
ENTRYPOINT ["java","-Djava.awt.headless=true","-XX:MaxRAMPercentage=70","-jar","/app/app.jar"]
