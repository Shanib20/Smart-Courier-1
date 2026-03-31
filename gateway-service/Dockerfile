FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY gateway-service/pom.xml gateway-service/pom.xml
RUN mvn -pl gateway-service -am dependency:go-offline
COPY gateway-service gateway-service
RUN mvn -pl gateway-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/gateway-service/target/gateway-service-1.0.0.jar app.jar
ENTRYPOINT ["java","-jar","/app/app.jar"]
