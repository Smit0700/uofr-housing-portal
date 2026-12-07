# ---- Stage 1: download the MySQL driver and compile the Java code ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
RUN mvn -q org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy \
      -Dartifact=com.mysql:mysql-connector-j:9.1.0 -DoutputDirectory=/build/lib
COPY src ./src
RUN mkdir out && javac --release 17 -encoding UTF-8 -d out $(find src -name '*.java')

# ---- Stage 2: small runtime image ----
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 10001 portal
COPY --from=build /build/out ./out
COPY --from=build /build/lib ./lib
COPY web ./web
COPY database ./database
USER portal
ENV PORT=8080 TZ=America/Regina
EXPOSE 8080
CMD ["sh", "-c", "exec java -Duser.timezone=\"$TZ\" -cp 'out:lib/*' society.App"]
