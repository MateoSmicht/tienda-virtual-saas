# Etapa 1: Compilación (Maven + Java 17)
FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /app
COPY . .
RUN mvn clean package -DskipTests

# Etapa 2: Ejecución (JRE liviano)
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=builder /app/target/*.jar app_tiendavirtual.jar
EXPOSE 8080
# Hora argentina: sin esto el contenedor usa UTC y las ventas de la noche cuentan para el día siguiente
ENTRYPOINT ["java", "-Duser.timezone=America/Argentina/Buenos_Aires", "-jar", "app_tiendavirtual.jar"]