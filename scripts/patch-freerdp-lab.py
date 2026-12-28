#!/usr/bin/env python3
"""Patch only exact anchors of the locked FreeRDP revision; fail on source drift."""
from pathlib import Path
import sys

root = Path(sys.argv[1])

def replace(path, old, new):
    file = root / path
    source = file.read_text()
    if source.count(old) != 1:
        raise SystemExit(f"Unexpected upstream source: {path}: {old[:80]}")
    file.write_text(source.replace(old, new, 1))

tls = "libfreerdp/crypto/tls.c"
replace(tls, "if (is_accepted(tls, cert))",
        "if (!settings->ExternalCertificateManagement && is_accepted(tls, cert))")
replace(tls, "if (is_accepted_fingerprint(cert, settings->CertificateAcceptedFingerprints))",
        "if (!settings->ExternalCertificateManagement &&\n\t\t    is_accepted_fingerprint(cert, settings->CertificateAcceptedFingerprints))")
replace(tls, '''\t\tif (instance->VerifyX509Certificate)
\t\t\tverification_status =
\t\t\t    instance->VerifyX509Certificate(instance, pemCert, length, hostname, port, flags);
\t\telse
\t\t\tWLog_ERR(TAG, "No VerifyX509Certificate callback registered!");

\t\tif (verification_status > 0)
\t\t{
\t\t\tif (!accept_cert(tls, cert))
\t\t\t\tgoto end;
\t\t}
\t\telse if (verification_status < 0)
\t\t{
\t\t\tWLog_ERR(TAG, "VerifyX509Certificate failed: (length = %" PRIuz ") status: [%d] %s",
\t\t\t         length, verification_status, pemCert);
\t\t\tgoto end;
\t\t}''', '''\t\t/* DroidJump: external policy is authoritative, never persist/cache an acceptance.
\t\t * The lab restricts the actual TLS connection to TLS 1.2 and ECDHE suites. */
\t\tverification_status = -1;
\t\tif (instance->VerifyX509Certificate && SSL_version(tls->ssl) == TLS1_2_VERSION &&
\t\t    instance->VerifyX509Certificate(instance, pemCert, length, hostname, port, flags) == 2)
\t\t\tverification_status = 1;
\t\tgoto end;''')
replace("libfreerdp/core/nego.c", '''static BOOL nego_try_connect(rdpNego* nego)
{
\tWINPR_ASSERT(nego);

\tswitch (nego->SelectedProtocol)''', '''static BOOL nego_try_connect(rdpNego* nego)
{
\tWINPR_ASSERT(nego);
\tconst rdpContext* context = transport_get_context(nego->transport);
\tWINPR_ASSERT(context);
\tif (freerdp_settings_get_bool(context->settings, FreeRDP_ExternalCertificateManagement) &&
\t    nego->SelectedProtocol != PROTOCOL_HYBRID && nego->SelectedProtocol != PROTOCOL_HYBRID_EX)
\t\treturn FALSE;

\tswitch (nego->SelectedProtocol)''')
replace("libfreerdp/core/freerdp.c",
        "if (freerdp_get_last_error(instance->context) == FREERDP_ERROR_CONNECT_TRANSPORT_FAILED)",
        "if (!freerdp_settings_get_bool(rdp->settings, FreeRDP_ExternalCertificateManagement) &&\n\t\t    freerdp_get_last_error(instance->context) == FREERDP_ERROR_CONNECT_TRANSPORT_FAILED)")
replace("libfreerdp/core/connection.c", '''BOOL rdp_client_redirect(rdpRdp* rdp)
{
\tWINPR_ASSERT(rdp);
''', '''BOOL rdp_client_redirect(rdpRdp* rdp)
{
\tWINPR_ASSERT(rdp);
\tif (freerdp_settings_get_bool(rdp->settings, FreeRDP_ExternalCertificateManagement))
\t\treturn FALSE;
''')
print("Applied DroidJump lab cache, TLS, NLA and reconnect guards")
