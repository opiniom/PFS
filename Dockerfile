FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY . .
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon -x test
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN groupadd -g 10001 pfs && useradd -u 10001 -g pfs pfs
COPY --from=build /src/build/libs/pfs-0.0.1-SNAPSHOT.jar /app/pfs.jar
USER pfs
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/pfs.jar"]
