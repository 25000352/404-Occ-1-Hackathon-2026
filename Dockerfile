FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY . .
RUN javac -d out backend/*.java
CMD ["java", "-cp", "out", "Server"]