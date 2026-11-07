FROM eclipse-temurin:17-jdk
RUN apt-get update -qq && DEBIAN_FRONTEND=noninteractive apt-get install -y -qq zip >/dev/null && rm -rf /var/lib/apt/lists/*
