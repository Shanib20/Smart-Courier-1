FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY auth-service/pom.xml auth-service/pom.xml
RUN mvn -pl auth-service -am dependency:go-offline
COPY auth-service auth-service
RUN mvn -pl auth-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/auth-service/target/auth-service-1.0.0.jar app.jar
ENTRYPOINT ["java","-jar","/app/app.jar"]
