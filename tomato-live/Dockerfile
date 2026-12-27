FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
ENV TZ=UTC
RUN apk add --no-cache wget && addgroup -S tomato && adduser -S tomato -G tomato
COPY --from=build /app/target/tomato-live-0.0.1-SNAPSHOT.jar app.jar
USER tomato
EXPOSE 8080
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-jar", "/app/app.jar"]
