# Private file storage with Supabase Storage S3

HireTrack keeps local filesystem storage as the default. For the backend, set `FILE_STORAGE_PROVIDER=supabase` to use Supabase Storage through its S3-compatible API. `FILE_STORAGE_PROVIDER=r2` continues to use the existing Cloudflare R2 adapter and configuration.

Resume, student verification, and company verification files still pass through their existing validation and authorization workflows. Object keys remain opaque UUIDs under `resumes/` and `verification-documents/`. The backend makes authenticated S3 operations; it does not create public URLs, presigned URLs, or public ACLs. Keep the Supabase bucket private. Do not put any Supabase S3 credentials in Vite/frontend variables.

## Render backend environment

Set the following variables only on the backend service:

| Variable | Value |
| --- | --- |
| `FILE_STORAGE_PROVIDER` | `supabase` |
| `SUPABASE_S3_ENDPOINT` | `https://mnjezjsoctkkybaskxdf.storage.supabase.co/storage/v1/s3` |
| `SUPABASE_S3_REGION` | `ap-northeast-1` |
| `SUPABASE_S3_BUCKET` | `hiretrack-private-files` |
| `SUPABASE_S3_ACCESS_KEY_ID` | S3 access key from Supabase Storage settings |
| `SUPABASE_S3_SECRET_ACCESS_KEY` | Matching S3 secret from Supabase Storage settings |

The endpoint, region, and bucket have non-secret defaults in `application.properties`; set them explicitly in Render if preferred. Access key ID and secret key have no source-controlled values and must be set through Render's protected environment configuration. Never log or commit them.

In Supabase, enable the Storage S3 protocol and generate S3 credentials in Storage settings. Use a private bucket. Supabase documents that server-side S3 access keys can access all S3 operations across buckets and bypass Storage RLS, so keep them exclusively in the backend and retain HireTrack's backend authentication and authorization checks. [Supabase S3 authentication](https://supabase.com/docs/guides/storage/s3/authentication)

The S3 client uses HTTPS endpoint override, the configured region, static backend credentials, and path-style access. Supabase's current S3 guidance also specifies `forcePathStyle: true` and the `/storage/v1/s3` endpoint. [Supabase S3 compatibility](https://supabase.com/docs/guides/storage/s3/compatibility)

## Existing objects and safe cutover

Changing `FILE_STORAGE_PROVIDER` does not move objects. Existing database rows continue to contain their current UUID storage keys, so those objects must exist in the selected provider before switching.

1. Keep the current provider and all source files/objects intact.
2. Pause uploads and replacements during copy.
3. Copy each object byte-for-byte to the private Supabase bucket under its same prefix and UUID key. Do not change database records.
4. Compare copied file sizes and SHA-256 checksums with existing metadata, and verify object counts by document type.
5. Test authenticated downloads through HireTrack for resumes and both verification document workflows.
6. Retain the original files/objects and a recoverable backup until those checks pass. Then set `FILE_STORAGE_PROVIDER=supabase`.

R2 remains available by selecting `FILE_STORAGE_PROVIDER=r2` with its existing R2 environment variables. Keep the old R2 configuration and data until the Supabase copy has been verified. This repository change does not perform a bulk copy or claim live Supabase connectivity.
