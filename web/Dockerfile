# The web files are the same on every kind of machine, so they are built once, on this one.
FROM --platform=$BUILDPLATFORM node:24-alpine AS ui
WORKDIR /web/ui
COPY ui/package.json ui/package-lock.json ./
RUN npm ci
COPY ui ./
RUN npm run build

FROM rust:1-alpine AS server
WORKDIR /web/server
# Builds the outside packages first, so that a change to our own code doesn't build them again.
COPY server/Cargo.toml server/Cargo.lock ./
RUN mkdir src && echo 'fn main() {}' > src/main.rs && cargo build --release --locked && rm -r src
COPY server/src src
COPY --from=ui /web/ui/dist /web/ui/dist
RUN touch src/main.rs && cargo build --release --locked && cp target/release/harmonious /harmonious
RUN mkdir /data

# Nothing but the program and the certificates it needs for HTTPS. Runs as user 65532.
FROM gcr.io/distroless/static-debian13:nonroot
COPY --from=server /harmonious /harmonious
# A new volume takes over the owner of this folder, so the program can write to it.
COPY --from=server --chown=65532:65532 /data /data
ENV HARMONIOUS_DATA=/data
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=5s CMD ["/harmonious", "health"]
ENTRYPOINT ["/harmonious"]
