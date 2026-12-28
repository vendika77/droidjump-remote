#include <jni.h>
#include <android/log.h>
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
    if (!instance) {
        __android_log_print(ANDROID_LOG_ERROR, "DroidJumpNative", "freerdp_new failed");
        return NULL;
    }
    if (!freerdp_context_new(instance)) {
        __android_log_print(ANDROID_LOG_ERROR, "DroidJumpNative", "freerdp_context_new failed");
        freerdp_free(instance);
        return NULL;
    }
    const BOOL configured = configure_closed_policy(instance);
    const BOOL ok = configured && policy_self_test(instance);
    if (!ok)
        __android_log_print(ANDROID_LOG_ERROR, "DroidJumpNative", "Probe policy: configured=%d verified=%d", configured, ok);
    const char* version = freerdp_get_version_string();
    jstring result = NULL;
    if (ok && version && strcmp(version, "3.35.0") == 0)
        result = (*env)->NewStringUTF(env, version);
    else if (ok)
        __android_log_print(ANDROID_LOG_ERROR, "DroidJumpNative", "Unexpected FreeRDP version: %s", version ? version : "(null)");
    freerdp_context_free(instance);
    freerdp_free(instance);
    return result;
}

/* Offline harness only: JNIEnv and local refs are valid on this one calling thread.
 * Never use this context in freerdp_connect or a worker thread. No cache/write/override.
 * A real session requires independent endpoint binding and lifecycle/cache review. */
typedef struct
{
    rdpContext context;
    JNIEnv* env;
    jclass verifier;
    jmethodID verify;
    const char* expected_host;
    UINT16 expected_port;
    BOOL endpoint_checked;
    BOOL verifier_returned;
} OfflineContext;

static int verify_x509_offline(freerdp* instance, const BYTE* data, size_t length,
                              const char* host, UINT16 port, DWORD flags)
{
    if (!instance || !instance->context || !data || length == 0 || length > 262144 ||
        !host || flags != VERIFY_CERT_FLAG_NONE)
        return 0;
    OfflineContext* ctx = (OfflineContext*)instance->context;
    if (!ctx->env || !ctx->verifier || !ctx->verify || !ctx->expected_host ||
        strcmp(host, ctx->expected_host) != 0 || port != ctx->expected_port)
        return 0;
    ctx->endpoint_checked = TRUE;
    JNIEnv* env = ctx->env;
    jbyteArray pem = (*env)->NewByteArray(env, (jsize)length);
    if (!pem || (*env)->ExceptionCheck(env))
        goto reject;
    (*env)->SetByteArrayRegion(env, pem, 0, (jsize)length, (const jbyte*)data);
    if ((*env)->ExceptionCheck(env))
        goto reject;
    jstring name = (*env)->NewStringUTF(env, ctx->expected_host);
    if (!name || (*env)->ExceptionCheck(env))
        goto reject;
    jboolean ok = (*env)->CallStaticBooleanMethod(env, ctx->verifier, ctx->verify, pem, name);
    if ((*env)->ExceptionCheck(env))
        goto reject;
    ctx->verifier_returned = TRUE;
    (*env)->DeleteLocalRef(env, name);
    (*env)->DeleteLocalRef(env, pem);
    return ok == JNI_TRUE ? 2 : 0;
reject:
    if ((*env)->ExceptionCheck(env))
        (*env)->ExceptionClear(env);
    if (pem)
        (*env)->DeleteLocalRef(env, pem);
    return 0;
}

/* Diagnostics: -1 harness error, 0 precheck rejected, 1 Java rejected, 2 Java accepted.
 * Only 2 is accepted by the Java boolean wrapper. No session or network access. */
JNIEXPORT jint JNICALL
Java_io_github_vendika77_droidjump_NativeRdp_nativeVerifyCertificateOffline(
    JNIEnv* env, jclass clazz, jbyteArray pem, jstring expected, jint expected_port,
    jstring peer, jint peer_port, jint flags)
{
    (void)clazz;
    if (!pem || !expected || !peer || expected_port < 1 || expected_port > 65535 ||
        peer_port < 1 || peer_port > 65535 || flags != 0)
        return 0;
    jsize length = (*env)->GetArrayLength(env, pem);
    if (length <= 0 || length > 262144 ||
        (*env)->GetStringUTFLength(env, expected) > 253 ||
        (*env)->GetStringUTFLength(env, peer) > 253)
        return 0;
    jint result = -1;
    const char* expected_host = NULL;
    const char* peer_host = NULL;
    jbyte* bytes = NULL;
    freerdp* instance = NULL;
    BOOL context_ready = FALSE;
    jclass verifier = (*env)->FindClass(env, "io/github/vendika77/droidjump/AndroidTlsVerifier");
    if (!verifier || (*env)->ExceptionCheck(env))
        goto cleanup;
    jmethodID method = (*env)->GetStaticMethodID(env, verifier, "verify", "([BLjava/lang/String;)Z");
    if (!method || (*env)->ExceptionCheck(env))
        goto cleanup;
    expected_host = (*env)->GetStringUTFChars(env, expected, NULL);
    if (!expected_host || (*env)->ExceptionCheck(env))
        goto cleanup;
    peer_host = (*env)->GetStringUTFChars(env, peer, NULL);
    if (!peer_host || (*env)->ExceptionCheck(env))
        goto cleanup;
    bytes = (*env)->GetByteArrayElements(env, pem, NULL);
    if (!bytes || (*env)->ExceptionCheck(env))
        goto cleanup;
    instance = freerdp_new();
    if (!instance)
        goto cleanup;
    instance->ContextSize = sizeof(OfflineContext);
    if (!freerdp_context_new(instance))
        goto cleanup;
    context_ready = TRUE;
    if (!configure_closed_policy(instance) || !policy_self_test(instance))
        goto cleanup;
    OfflineContext* ctx = (OfflineContext*)instance->context;
    ctx->env = env;
    ctx->verifier = verifier;
    ctx->verify = method;
    ctx->expected_host = expected_host;
    ctx->expected_port = (UINT16)expected_port;
    ctx->endpoint_checked = FALSE;
    ctx->verifier_returned = FALSE;
    instance->VerifyX509Certificate = verify_x509_offline;
    const int decision = instance->VerifyX509Certificate(instance, (const BYTE*)bytes, (size_t)length,
                peer_host, (UINT16)peer_port, (DWORD)flags);
    if (ctx->verifier_returned)
        result = decision == 2 ? 2 : 1;
    else if (!ctx->endpoint_checked)
        result = 0;
    instance->VerifyX509Certificate = reject_x509;
cleanup:
    if (context_ready)
        freerdp_context_free(instance);
    if (instance)
        freerdp_free(instance);
    if (bytes)
        (*env)->ReleaseByteArrayElements(env, pem, bytes, JNI_ABORT);
    if (peer_host)
        (*env)->ReleaseStringUTFChars(env, peer, peer_host);
    if (expected_host)
        (*env)->ReleaseStringUTFChars(env, expected, expected_host);
    if (verifier)
        (*env)->DeleteLocalRef(env, verifier);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        return -1;
    }
    return result;
}
