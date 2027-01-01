# Filer — Resumable Chunked File Upload Platform

**Filer** is a full-stack, resumable chunked file upload application built with **Angular 16**, **Spring Boot (Java 17)**, **Redis**, and **Cloudflare R2 (S3-compatible object storage)**.

- **Live App:** https://filer.p-app-hub.workers.dev

---

## Key Features

- **5 MB Chunked Uploads:** Files are sliced lazily in the browser (`file.slice`) and uploaded sequentially via RxJS `concatMap` to prevent timeouts and memory spikes.
- **End-to-End SHA-256 Integrity Verification:** Every chunk is hashed in the browser using the Web Crypto API (`crypto.subtle.digest`) and verified by Spring Boot before acceptance, followed by a full-file SHA-256 check on completion.
- **Idempotent Retries & Resume Support:** Active `UploadSession` metadata (24-hour TTL) and uploaded chunk indices are stored atomically in **Redis**, allowing duplicate chunk retries to be safely ignored and interrupted uploads to resume via `GET /upload/status/{uploadId}`.
- **Cloudflare R2 Storage & Presigned Downloads:** Verified files are persisted to a private **Cloudflare R2** bucket using the AWS S3 Java SDK (`S3Client`) and served via 5-minute temporary signed URLs (`S3Presigner`).
- **Security Validations:** Path-traversal filename sanitization, 100 MB max file size enforcement, and file extension allowlisting on both frontend and backend.

---

## Tech Stack

- **Frontend:** Angular 16 (Standalone Components, Signals, RxJS), Web Crypto API, Cloudflare Workers Static Assets
- **Backend:** Java 17, Spring Boot, AWS S3 SDK v2, Render (Docker)
- **State & Cache:** Upstash Redis (`RedisTemplate`)
- **Object Storage:** Cloudflare R2
- **Local Orchestration:** Docker Compose, Nginx Reverse Proxy

---

## API Endpoints

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/upload/init` | Validates file metadata, creates an `uploadId`, and stores `UploadSession` in Redis |
| `PUT` | `/upload/chunks` | Verifies per-chunk SHA-256 hash, stores chunk, and records `chunkIndex` in Redis |
| `GET` | `/upload/status/{uploadId}` | Returns uploaded and missing chunk indices for resuming |
| `POST` | `/upload/complete` | Merges chunks, verifies final file SHA-256 hash, uploads to R2, and cleans up temp chunks |
| `GET` | `/upload/download/{uploadId}` | Generates a 5-minute presigned R2 download URL |

---

## Running Locally with Docker

1. Create a `.env` file in the root directory with your Cloudflare R2 credentials:
   ```env
   R2_ENDPOINT=https://<ACCOUNT_ID>.r2.cloudflarestorage.com
   R2_ACCESS_KEY=<your-r2-access-key>
   R2_SECRET_KEY=<your-r2-secret-key>
   R2_BUCKET=resumio-uploads
   ```
2. Start Redis, Spring Boot, and Angular + Nginx:
   ```bash
   docker compose up --build
   ```
3. Open `http://localhost:8081`.
