FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY tracking-service/pom.xml tracking-service/pom.xml
RUN mvn -pl tracking-service -am dependency:go-offline
COPY tracking-service tracking-service
RUN mvn -pl tracking-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/tracking-service/target/tracking-service-1.0.0.jar app.jar
ENTRYPOINT ["java","-jar","/app/app.jar"]
