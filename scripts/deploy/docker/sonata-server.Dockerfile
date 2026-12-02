FROM eclipse-temurin:25-jre AS java-runtime

FROM postgres:16

RUN apt-get update \
    && apt-get install -y --no-install-recommends default-mysql-client \
    && rm -rf /var/lib/apt/lists/*

COPY --from=java-runtime /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk
ENV PATH="${JAVA_HOME}/bin:${PATH}"

WORKDIR /app
COPY sonata-server.jar /app/sonata-server.jar
# ScalarDB's schema loader requires a real filesystem path
COPY scalar-tpcc-schema.json /app/config/scalar-tpcc-schema.json

EXPOSE 4778
ENTRYPOINT ["java", "-jar", "/app/sonata-server.jar"]
