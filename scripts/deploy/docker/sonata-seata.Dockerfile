FROM eclipse-temurin:25-jre

# The session store and logs default to /seata-server/sessionStore and /root/logs/seata
WORKDIR /seata-server
COPY seata-server/lib/ lib/
COPY seata-server/target/seata-server.jar seata-server.jar

EXPOSE 8091
ENTRYPOINT ["java", "-Dloader.path=lib", "-jar", "seata-server.jar"]
