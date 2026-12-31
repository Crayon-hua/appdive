FROM --platform=$BUILDPLATFORM golang:1.26-alpine AS build
WORKDIR /src
COPY go.* ./
RUN go mod download
COPY *.go init.sql ./
ARG TARGETARCH
RUN CGO_ENABLED=0 GOARCH=$TARGETARCH go build -trimpath -o /api .
FROM alpine:3.22
RUN apk add --no-cache ca-certificates
COPY --from=build /api /api
USER 65532
ENTRYPOINT ["/api"]

