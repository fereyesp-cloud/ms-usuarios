# El JAR se construye antes con ./mvnw package (en GitHub Actions o en local)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/*.jar app.jar
EXPOSE 8081
# El wallet se monta en /app/wallet al ejecutar el contenedor; nunca se copia a la imagen
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
