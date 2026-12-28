FROM eclipse-temurin:17-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends webp \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app

# Gradle로 빌드된 jar를 넣어서 실행만 함
COPY build/libs/*.jar /app/app.jar

EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
