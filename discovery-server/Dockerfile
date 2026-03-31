FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY discovery-server/pom.xml discovery-server/pom.xml
RUN mvn -pl discovery-server -am dependency:go-offline
COPY discovery-server discovery-server
RUN mvn -pl discovery-server -am clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/discovery-server/target/discovery-server-1.0.0.jar app.jar
ENTRYPOINT ["java","-jar","/app/app.jar"]
