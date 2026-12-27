FROM eclipse-temurin:21-jre
WORKDIR /app
COPY target/liteoss-*.jar /app/liteoss.jar
USER 10001:10001
EXPOSE 8081 8082
ENTRYPOINT ["java", "-jar", "/app/liteoss.jar"]
