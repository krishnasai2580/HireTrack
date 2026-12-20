# Resend HTTPS email provider

HireTrack supports two outbound email providers. `MAIL_PROVIDER=smtp` (the default) keeps the existing Gmail SMTP setup for local development. Set `MAIL_PROVIDER=resend` on the backend to send through Resend's HTTPS Email API instead. Student email OTPs and Admin-approved temporary passwords are sent through the shared provider-neutral sender. A password-reset request creates an in-app Admin notification and does not send an email. Existing message content and security rules remain in their service workflows.

## Configure Resend

1. Create a Resend account and an API key with email-sending permission.
2. Verify a domain you control in Resend and configure the DNS records Resend requires. Use a sender address on that verified domain.
3. In the Render backend service's protected environment settings, add:

   | Variable | Value |
   | --- | --- |
   | `MAIL_PROVIDER` | `resend` |
   | `RESEND_API_KEY` | API key from Resend; keep private |
   | `RESEND_FROM_EMAIL` | Sender address on the verified domain |
   | `RESEND_FROM_NAME` | Display name, for example `HireTrack` |

Do not add these values to Vite/frontend variables, source control, or logs. `RESEND_API_KEY` and the sender fields have no secret values in the repository. The application calls `https://api.resend.com/emails` over HTTPS with a bearer API key, a JSON text-email request, and a 10-second request timeout. Non-2xx responses and transport failures are treated as delivery failures; provider response bodies and credentials are not logged.

When Resend is selected, the Gmail SMTP variables are not used by HireTrack's email sender. To return to SMTP locally, set `MAIL_PROVIDER=smtp` and configure the existing `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, and `MAIL_SMTP_STARTTLS_ENABLE` variables.

Resend's API requires a bearer API key and accepts send requests at `/emails`; use a verified sender domain for delivery to arbitrary recipients. See [Resend API authentication](https://resend.com/features/email-api) and [send email API examples](https://resend.com/aws-lambda).
