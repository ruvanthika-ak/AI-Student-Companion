FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY backend /app/backend
RUN javac -cp backend/mysql-connector-j-26.10.0.jar backend/BackendServer.java
EXPOSE 8080
CMD ["java", "-cp", ".:backend/mysql-connector-j-26.10.0.jar", "backend.BackendServer"]