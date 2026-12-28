#include <jni.h>
#include <freerdp/freerdp.h>
#include <string.h>

/* Until an independently tested trust-chain and hostname verifier is implemented,
 * external certificate management rejects every certificate. No TOFU or override. */
static int reject_x509(freerdp* instance, const BYTE* data, size_t length,
                       const char* host, UINT16 port, DWORD flags)
{
    (void)instance; (void)data; (void)length; (void)host; (void)port; (void)flags;
    return 0;
}

static BOOL configure_closed_policy(freerdp* instance)
{
    rdpSettings* s = instance->context->settings;
    instance->VerifyX509Certificate = reject_x509;
    return freerdp_settings_set_bool(s, FreeRDP_ExternalCertificateManagement, TRUE)
        && freerdp_settings_set_bool(s, FreeRDP_IgnoreCertificate, FALSE)
        && freerdp_settings_set_bool(s, FreeRDP_AutoAcceptCertificate, FALSE)
        && freerdp_settings_set_bool(s, FreeRDP_AutoDenyCertificate, TRUE)
        && freerdp_settings_set_uint32(s, FreeRDP_AuthenticationLevel, 2)
        && freerdp_settings_set_string(s, FreeRDP_CertificateAcceptedFingerprints, NULL)
        && freerdp_settings_set_bool(s, FreeRDP_RdpSecurity, FALSE)
        && freerdp_settings_set_bool(s, FreeRDP_TlsSecurity, TRUE)
        && freerdp_settings_set_bool(s, FreeRDP_NlaSecurity, TRUE);
}

static BOOL policy_self_test(freerdp* instance)
{
    rdpSettings* s = instance->context->settings;
    const BYTE sample[] = { 0x30, 0x00 };
    return freerdp_settings_get_bool(s, FreeRDP_ExternalCertificateManagement)
        && !freerdp_settings_get_bool(s, FreeRDP_IgnoreCertificate)
        && !freerdp_settings_get_bool(s, FreeRDP_AutoAcceptCertificate)
        && freerdp_settings_get_bool(s, FreeRDP_AutoDenyCertificate)
        && freerdp_settings_get_uint32(s, FreeRDP_AuthenticationLevel) == 2
        && !freerdp_settings_get_string(s, FreeRDP_CertificateAcceptedFingerprints)
        && !freerdp_settings_get_bool(s, FreeRDP_RdpSecurity)
        && freerdp_settings_get_bool(s, FreeRDP_TlsSecurity)
        && freerdp_settings_get_bool(s, FreeRDP_NlaSecurity)
        && instance->VerifyX509Certificate == reject_x509
        && reject_x509(instance, sample, sizeof(sample), "example.invalid", 3389, 0) == 0
        && reject_x509(instance, NULL, 0, NULL, 0, VERIFY_CERT_FLAG_CHANGED) == 0
        && reject_x509(instance, sample, sizeof(sample), "example.invalid", 443, VERIFY_CERT_FLAG_GATEWAY) == 0;
}

/* Allocates and frees an actual FreeRDP client context; never calls freerdp_connect.
 * Empty result is a hard failure. No credentials or host are accepted at this boundary. */
JNIEXPORT jstring JNICALL
Java_io_github_vendika77_droidjump_NativeRdp_nativeProbe(JNIEnv* env, jclass clazz)
{
    (void)clazz;
    freerdp* instance = freerdp_new();
    if (!instance)
        return NULL;
    if (!freerdp_context_new(instance)) {
        freerdp_free(instance);
        return NULL;
    }
    const BOOL ok = configure_closed_policy(instance) && policy_self_test(instance);
    const char* version = freerdp_get_version_string();
    jstring result = NULL;
    if (ok && version && strcmp(version, "3.35.0") == 0)
        result = (*env)->NewStringUTF(env, version);
    freerdp_context_free(instance);
    freerdp_free(instance);
    return result;
}
