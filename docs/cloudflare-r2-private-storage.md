# Private file storage with Cloudflare R2

Cloudflare R2 remains a supported fallback. HireTrack also supports Supabase Storage through its S3-compatible endpoint when `FILE_STORAGE_PROVIDER=supabase`; see [the Supabase S3 storage guide](supabase-s3-private-storage.md). Keep this R2 configuration and its source objects until any provider cutover copy is verified.

HireTrack supports local private filesystem storage for development and Cloudflare R2 for deployment. The default is local storage (`FILE_STORAGE_PROVIDER=local`); no R2 credentials are needed for local development. R2 is selected explicitly with `FILE_STORAGE_PROVIDER=r2`.

All resume, student educational-verification, and company-verification files continue through the existing validation, metadata, ownership, and authorization services. R2 objects are written to the configured bucket under `resumes/<UUID>` or `verification-documents/<UUID>`. Database storage keys remain opaque UUIDs. Downloads continue through authenticated backend endpoints; no public URLs or presigned URLs are generated. The application does not set an object ACL. Keep the R2 bucket private and do not enable public bucket access or public custom domains.

## Render environment variables

Set these in the backend service environment, never in frontend/Vite variables or source control:

| Variable | Value |
| --- | --- |
| `FILE_STORAGE_PROVIDER` | `r2` |
| `R2_ACCOUNT_ID` | Cloudflare account ID |
| `R2_ACCESS_KEY_ID` | Dedicated R2 API token access key with access only to this bucket |
| `R2_SECRET_ACCESS_KEY` | Matching R2 API token secret |
| `R2_BUCKET_NAME` | Private bucket name |
| `R2_ENDPOINT` | Optional override; otherwise derived as `https://<R2_ACCOUNT_ID>.r2.cloudflarestorage.com` |
| `R2_REGION` | `auto` (default) |

The configured endpoint must be HTTPS and match the configured account's R2 endpoint. The R2 token should have only the object read/write permissions the service requires and be scoped to the intended bucket. Rotating or revoking it is managed in Cloudflare; never log or commit it.

## Local development

Leave `FILE_STORAGE_PROVIDER` unset or set it to `local`. Existing directories remain controlled by `RESUME_STORAGE_DIR` and `VERIFICATION_DOCUMENT_STORAGE_DIR` (with the existing company-document directory fallback). These directories are private backend storage and must not be placed under `frontend/public`, served as static content, or committed.

## Existing local files and cutover

Changing the provider does not move files. Before enabling R2 for any environment with existing uploaded files:

1. Keep the current local provider and source directories intact; do not delete or overwrite them.
2. Arrange a controlled maintenance window to stop uploads and replacements while copying.
3. Use an authorized migration utility/operator process to copy each existing file byte-for-byte into the private bucket under the prefix matching its document class (`resumes/` or `verification-documents/`) and its existing UUID storage key. Do not change database references.
4. Verify every copied object against the stored size and SHA-256 metadata, confirm counts by document class, and test authenticated downloads for a small sample using the existing backend authorization paths.
5. Retain the original local files and a recoverable backup until the R2 copy and downloads have been verified. Only then enable `FILE_STORAGE_PROVIDER=r2`.

This change does not include a bulk migration command. If the old files are on an ephemeral host or their source directory is unavailable, recover them from a trusted backup before switching. R2 production readiness remains blocked until all existing referenced files have been copied and verified, and the private bucket/token have been configured and tested in the deployment environment.
