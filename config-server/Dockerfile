FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY config-server/pom.xml config-server/pom.xml
RUN mvn -pl config-server -am dependency:go-offline
COPY config-server config-server
RUN mvn -pl config-server -am clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/config-server/target/config-server-1.0.0.jar app.jar
ENTRYPOINT ["java","-jar","/app/app.jar"]
