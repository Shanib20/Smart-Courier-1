FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY delivery-service/pom.xml delivery-service/pom.xml
RUN mvn -pl delivery-service -am dependency:go-offline
COPY delivery-service delivery-service
RUN mvn -pl delivery-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/delivery-service/target/delivery-service-1.0.0.jar app.jar
ENTRYPOINT ["java","-jar","/app/app.jar"]
