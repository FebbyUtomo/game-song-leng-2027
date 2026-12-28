FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY src/id/febby/songleng/Game.java src/id/febby/songleng/RoomApi.java server/Spectator.java server/RoomServer.java ./
RUN javac -encoding UTF-8 -d classes *.java

FROM eclipse-temurin:17-jre
COPY --from=build /app/classes /app
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-Dsun.net.httpserver.maxReqTime=10", "-Dsun.net.httpserver.maxRspTime=10", "-cp", "/app", "id.febby.songleng.RoomServer"]
