# syntax=docker/dockerfile:1
# Homedroid for Linux as a container. Build from the repository root:
#
#   docker compose -f server-linux/docker-compose.yml up -d --build
#   (or: docker build -f server-linux/Dockerfile -t homedroid-server .)
#
# Three stages: the Kotlin server (JDK + Gradle), the daemons it runs (sshd, proot, Caddy),
# and a small runtime image with a JRE and the /system/bin layout upstream expects.

# --- 1. Server: compiles the unchanged upstream sources plus the Linux stand-ins ---
FROM eclipse-temurin:21-jdk-noble AS server
WORKDIR /src
COPY gradle gradle
COPY app/build.gradle.kts app/
COPY app/src app/src
COPY server-linux server-linux
RUN --mount=type=cache,target=/root/.gradle \
    java -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain \
      -p server-linux installDist --no-daemon --console=plain -q

# --- 2. Daemons: sshd, Tailscale, Cloudflare Tunnel (Go), termux proot, Caddy, under the
#        APK's lib<name>.so names ---
FROM golang:1.26-bookworm AS native
RUN apt-get update && apt-get install -y --no-install-recommends libtalloc-dev \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /src
COPY native native
COPY server-linux/scripts server-linux/scripts
RUN --mount=type=cache,target=/root/go/pkg/mod \
    --mount=type=cache,target=/root/.cache \
    bash server-linux/scripts/build-native.sh /out

# --- 3. Runtime ---
FROM eclipse-temurin:21-jre-noble
# mksh: Android's shell, which upstream runs as /system/bin/sh (SSH shells use its syntax).
# libtalloc2: proot. The rest are everyday tools for SSH shells and the dashboard terminal.
RUN apt-get update && apt-get install -y --no-install-recommends \
      mksh libtalloc2 tini ca-certificates procps iproute2 iputils-ping curl less xz-utils \
    && rm -rf /var/lib/apt/lists/*

# Upstream runs a few Android tools by absolute path and puts /system/bin:/system/xbin on PATH.
RUN mkdir -p /system/bin \
    && ln -s /usr/bin/mksh /system/bin/sh \
    && for t in rm env setsid true; do ln -s "/usr/bin/$t" "/system/bin/$t"; done \
    && ln -s /usr/bin /system/xbin

# Runs as an ordinary user, like the app on a phone. uid 1000 (the base image's "ubuntu" user
# is removed so the id is free).
RUN userdel -r ubuntu 2>/dev/null || true; \
    useradd --uid 1000 --user-group --home-dir /data --no-create-home --shell /system/bin/sh homedroid \
    && mkdir -p /data && chown homedroid:homedroid /data

COPY --from=server /src/server-linux/build/install/homedroid-server /opt/homedroid
COPY --from=native /out /opt/homedroid/native
COPY server-linux/docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
RUN sed -i 's/\r$//' /usr/local/bin/docker-entrypoint.sh && chmod 755 /usr/local/bin/docker-entrypoint.sh

ENV HOMEDROID_HOME=/data \
    PATH=/opt/homedroid/bin:$PATH
USER homedroid
WORKDIR /data
VOLUME /data
# dashboard, cluster, SSH/SFTP, web hosting (apps add their own ports)
EXPOSE 8800 8801 8022 8080
STOPSIGNAL SIGTERM
ENTRYPOINT ["tini", "--", "docker-entrypoint.sh"]
