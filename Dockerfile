FROM eclipse-temurin:21-jre-jammy AS runtime
FROM postgres:17-bookworm
COPY --from=runtime /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk PATH=/opt/java/openjdk/bin:$PATH
RUN apt-get update && apt-get install -y --no-install-recommends curl fontconfig fonts-dejavu-core \
 && rm -rf /var/lib/apt/lists/* && groupadd -g 10001 lumina \
 && useradd -u 10001 -g lumina --no-create-home lumina \
 && mkdir -p /data/rdf /data/repository /data/backups && chown -R 10001:10001 /data
WORKDIR /app
COPY dist/lumina-integral.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-Djava.awt.headless=true","-XX:MaxRAMPercentage=70","-jar","/app/app.jar"]
