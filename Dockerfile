# Jura empacotado para hospedagem (Render). Compila dentro do Docker; nada do computador entra na imagem
# alem do codigo (ver .dockerignore: a pasta data, com o banco e os arquivos dos clientes, fica de fora).

FROM eclipse-temurin:21-jdk AS compilacao
WORKDIR /codigo
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sh mvnw -q -B dependency:go-offline -DskipTests || true
COPY src src
RUN sh mvnw -q -B -DskipTests package && cp target/escritorio-*.jar /codigo/jura.jar

FROM eclipse-temurin:21-jre
# Horario de Brasilia: consultas aos tribunais as 7h e 13h e datas dos prazos
ENV TZ=America/Sao_Paulo
RUN useradd --system --create-home jura
USER jura
WORKDIR /app
COPY --from=compilacao /codigo/jura.jar jura.jar
# Plano gratuito: 512 MB de memoria para tudo
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1 -Duser.timezone=America/Sao_Paulo"
EXPOSE 10000
CMD ["java", "-jar", "jura.jar"]
