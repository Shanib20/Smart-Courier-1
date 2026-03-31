FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY admin-service/pom.xml admin-service/pom.xml
RUN mvn -pl admin-service -am dependency:go-offline
COPY admin-service admin-service
RUN mvn -pl admin-service -am clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/admin-service/target/admin-service-1.0.0.jar app.jar
ENTRYPOINT ["java","-jar","/app/app.jar"]
