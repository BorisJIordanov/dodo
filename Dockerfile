# dodo with everything it needs, so that a computer needs only Docker.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /dodo
COPY .mvn .mvn
COPY pom.xml .
COPY src/main src/main
# The camera libraries come for every system. This image needs only the one for Linux.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -DskipTests -Djavacpp.platform=linux-x86_64 package \
    && mv target/dodo-parking-*.jar dodo.jar

FROM eclipse-temurin:21-jre
RUN useradd --create-home dodo
# These two find the video behind a YouTube link.
COPY --from=denoland/deno:bin /deno /usr/local/bin/deno
ADD --chmod=755 https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp_linux /usr/local/bin/yt-dlp
COPY --from=build /dodo/dodo.jar /dodo.jar
USER dodo
EXPOSE 8080
CMD ["java", "-jar", "/dodo.jar"]
