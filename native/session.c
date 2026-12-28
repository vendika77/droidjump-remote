/* Experimental lab only. The worker owns all FreeRDP calls except signaling its abort event. */
#include <jni.h>
#include <freerdp/freerdp.h>
#include <freerdp/settings.h>
#include <winpr/synch.h>
#include <pthread.h>
#include <string.h>
#include <stdint.h>

enum { FAILED=0, DISCONNECTED=1, TLS_REJECTED=2, CANCELLED=3, TIMED_OUT=4, INTERNAL=5 };
#define MAX_SECRET 512
typedef struct {
    rdpContext context;
    JavaVM* vm;
    pthread_t owner;
    jclass verifier;
    jmethodID method;
    const char* host;
    UINT16 port;
    char user[MAX_SECRET+1], domain[MAX_SECRET+1], password[MAX_SECRET+1];
    BOOL verified, rejected;
} LabContext;

static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static jlong active;
static int stop_reason;
static BOOL running;
static rdpContext* live;

static void wipe(void* ptr, size_t size) {
    volatile unsigned char* p = ptr;
    while (size--) *p++ = 0;
}
static int stopped(void) {
    pthread_mutex_lock(&lock);
    int reason = stop_reason;
    pthread_mutex_unlock(&lock);
    return reason;
}
static BOOL preconnect(freerdp* instance) {
    (void)instance;
    /* FreeRDP resets its abort event before PreConnect. Check the sticky cancellation. */
    return stopped() == 0;
}
static int verify_peer(freerdp* instance, const BYTE* bytes, size_t length,
                       const char* host, UINT16 port, DWORD flags) {
    LabContext* ctx = (LabContext*)instance->context;
    JNIEnv* env = NULL;
    if (!pthread_equal(ctx->owner, pthread_self()) || stopped() || ctx->verified ||
        !bytes || !length || length > 262144 || !host ||
        strcmp(host, ctx->host) || port != ctx->port || flags != VERIFY_CERT_FLAG_NONE ||
        (*ctx->vm)->GetEnv(ctx->vm, (void**)&env, JNI_VERSION_1_6) != JNI_OK)
        return 0;
    ctx->rejected = TRUE;
    if ((*env)->PushLocalFrame(env, 4) < 0) {
        (*env)->ExceptionClear(env);
        return 0;
    }
    jbyteArray pem = (*env)->NewByteArray(env, (jsize)length);
    jstring name = NULL;
    jboolean accepted = JNI_FALSE;
    if (pem && !(*env)->ExceptionCheck(env)) {
        (*env)->SetByteArrayRegion(env, pem, 0, (jsize)length, (const jbyte*)bytes);
        if (!(*env)->ExceptionCheck(env))
            name = (*env)->NewStringUTF(env, ctx->host);
        if (name && !(*env)->ExceptionCheck(env))
            accepted = (*env)->CallStaticBooleanMethod(env, ctx->verifier, ctx->method, pem, name);
    }
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        accepted = JNI_FALSE;
    }
    (*env)->PopLocalFrame(env, NULL);
    if (accepted != JNI_TRUE || stopped())
        return 0;
    /* Never place identity in the cleartext X.224 cookie. This is reached only after
       the patched TLS path has validated the server, before CredSSP starts. */
    rdpSettings* s = instance->context->settings;
    if (!freerdp_settings_set_string(s, FreeRDP_Username, ctx->user) ||
        !freerdp_settings_set_string(s, FreeRDP_Domain, ctx->domain) ||
        !freerdp_settings_set_string(s, FreeRDP_Password, ctx->password))
        return 0;
    wipe(ctx->password, sizeof(ctx->password));
    ctx->verified = TRUE;
    ctx->rejected = FALSE;
    return 2;
}
static BOOL configure(rdpSettings* s, const char* host, UINT16 port, UINT32 ms) {
#define B(key, value) freerdp_settings_set_bool(s, FreeRDP_##key, value)
#define U(key, value) freerdp_settings_set_uint32(s, FreeRDP_##key, value)
#define S(key, value) freerdp_settings_set_string(s, FreeRDP_##key, value)
    return S(ServerHostname, host) && U(ServerPort, port) &&
        S(Username, NULL) && S(Domain, NULL) && S(Password, NULL) &&
        B(ExternalCertificateManagement, TRUE) && B(IgnoreCertificate, FALSE) &&
        B(AutoAcceptCertificate, FALSE) && B(AutoDenyCertificate, TRUE) &&
        U(AuthenticationLevel, 2) && S(CertificateAcceptedFingerprints, NULL) &&
        B(Authentication, TRUE) && B(AuthenticationOnly, FALSE) &&
        B(RemoteCredentialGuard, FALSE) && B(RestrictedAdminModeRequired, FALSE) &&
        B(NlaSecurity, TRUE) && B(TlsSecurity, FALSE) &&
        B(RdpSecurity, FALSE) && B(ExtSecurity, FALSE) && B(AadSecurity, FALSE) &&
        B(RdstlsSecurity, FALSE) && B(GatewayEnabled, FALSE) &&
        B(GatewayArmTransport, FALSE) && U(ProxyType, PROXY_TYPE_IGNORE) &&
        B(AutoReconnectionEnabled, FALSE) && B(SupportMultitransport, FALSE) &&
        B(RedirectClipboard, FALSE) && B(DeviceRedirection, FALSE) &&
        B(RedirectDrives, FALSE) && B(RedirectPrinters, FALSE) &&
        B(RedirectSmartCards, FALSE) && B(AudioPlayback, FALSE) &&
        S(ActionScript, NULL) && S(TlsSecretsFile, NULL) &&
        U(TlsSecLevel, 2) &&
        freerdp_settings_set_uint16(s, FreeRDP_TLSMinVersion, 0x0303) &&
        freerdp_settings_set_uint16(s, FreeRDP_TLSMaxVersion, 0x0303) &&
        S(AllowedTlsCiphers, "ECDHE-RSA-AES128-GCM-SHA256:ECDHE-RSA-AES256-GCM-SHA384:ECDHE-ECDSA-AES128-GCM-SHA256:ECDHE-ECDSA-AES256-GCM-SHA384") &&
        U(TcpConnectTimeout, ms);
#undef B
#undef U
#undef S
}
static BOOL copy_ascii(JNIEnv* env, jbyteArray value, char* out, BOOL allow_empty) {
    if (!value) return FALSE;
    jsize n = (*env)->GetArrayLength(env, value);
    if (n > MAX_SECRET || (!allow_empty && n == 0)) return FALSE;
    (*env)->GetByteArrayRegion(env, value, 0, n, (jbyte*)out);
    if ((*env)->ExceptionCheck(env)) return FALSE;
    for (jsize i = 0; i < n; i++)
        if ((unsigned char)out[i] < 32 || (unsigned char)out[i] > 126) return FALSE;
    out[n] = 0;
    return TRUE;
}
JNIEXPORT jboolean JNICALL
Java_io_github_vendika77_droidjump_LabSession_reserve(JNIEnv* env, jclass cls, jlong token) {
    (void)env; (void)cls;
    pthread_mutex_lock(&lock);
    BOOL ok = token > 0 && active == 0;
    if (ok) { active = token; stop_reason = 0; running = FALSE; }
    pthread_mutex_unlock(&lock);
    return ok ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL
Java_io_github_vendika77_droidjump_LabSession_stop(JNIEnv* env, jclass cls, jlong token, jint why) {
    (void)env; (void)cls;
    pthread_mutex_lock(&lock);
    if (active == token && !stop_reason && (why == CANCELLED || why == TIMED_OUT)) {
        stop_reason = why;
        if (live) (void)SetEvent(freerdp_abort_event(live));
    }
    pthread_mutex_unlock(&lock);
}
JNIEXPORT jint JNICALL
Java_io_github_vendika77_droidjump_LabSession_run(JNIEnv* env, jclass cls, jlong token,
    jstring endpoint, jint port, jint ms, jbyteArray user, jbyteArray domain, jbyteArray password) {
    (void)cls;
    pthread_mutex_lock(&lock);
    BOOL reserved = active == token && token > 0 && !running;
    if (reserved) running = TRUE;
    pthread_mutex_unlock(&lock);
    if (!reserved) return INTERNAL;
    int result = INTERNAL;
    freerdp* instance = NULL;
    LabContext* ctx = NULL;
    const char* host = NULL;
    jclass verifier = NULL;
    if (stopped()) goto done;
    if (!endpoint || port < 1 || port > 65535 || ms < 500 || ms > 60000) goto done;
    host = (*env)->GetStringUTFChars(env, endpoint, NULL);
    if (!host || (*env)->ExceptionCheck(env)) goto done;
    verifier = (*env)->FindClass(env, "io/github/vendika77/droidjump/AndroidTlsVerifier");
    if (!verifier || (*env)->ExceptionCheck(env)) goto done;
    jmethodID method = (*env)->GetStaticMethodID(env, verifier, "verify", "([BLjava/lang/String;)Z");
    if (!method || (*env)->ExceptionCheck(env)) goto done;
    instance = freerdp_new();
    if (!instance) goto done;
    instance->ContextSize = sizeof(LabContext);
    if (!freerdp_context_new(instance)) goto done;
    ctx = (LabContext*)instance->context;
    if ((*env)->GetJavaVM(env, &ctx->vm) != JNI_OK) goto done;
    ctx->owner = pthread_self();
    ctx->verifier = verifier;
    ctx->method = method;
    ctx->host = host;
    ctx->port = (UINT16)port;
    if (!copy_ascii(env, user, ctx->user, FALSE) ||
        !copy_ascii(env, domain, ctx->domain, TRUE) ||
        !copy_ascii(env, password, ctx->password, FALSE) ||
        !configure(instance->context->settings, host, (UINT16)port, (UINT32)ms)) goto done;
    instance->PreConnect = preconnect;
    instance->VerifyX509Certificate = verify_peer;
    pthread_mutex_lock(&lock);
    live = instance->context;
    pthread_mutex_unlock(&lock);
    if (stopped()) goto done;
    BOOL connected = freerdp_connect(instance);
    /* FreeRDP disconnects on ordinary failed connects itself; explicitly close successful
       connections and never expose a desktop/session handle. */
    if (connected) {
        UINT32 protocol = freerdp_settings_get_uint32(instance->context->settings, FreeRDP_SelectedProtocol);
        BOOL disconnected = freerdp_disconnect(instance);
        /* MS-RDPBCGR: HYBRID=2, HYBRID_EX=8. Verify again before reporting success. */
        result = ctx->verified && (protocol == 2 || protocol == 8) && disconnected ? DISCONNECTED : INTERNAL;
    } else {
        result = ctx->rejected ? TLS_REJECTED : FAILED;
    }
done:
    pthread_mutex_lock(&lock);
    live = NULL; /* no cancellation thread may touch context after this point */
    pthread_mutex_unlock(&lock);
    if (ctx) {
        wipe(ctx->user, sizeof(ctx->user));
        wipe(ctx->domain, sizeof(ctx->domain));
        wipe(ctx->password, sizeof(ctx->password));
        freerdp_context_free(instance);
    }
    if (instance) freerdp_free(instance);
    if (verifier) (*env)->DeleteLocalRef(env, verifier);
    if (host) (*env)->ReleaseStringUTFChars(env, endpoint, host);
    if ((*env)->ExceptionCheck(env)) { (*env)->ExceptionClear(env); result = INTERNAL; }
    pthread_mutex_lock(&lock);
    if (stop_reason) result = stop_reason;
    active = 0;
    running = FALSE;
    stop_reason = 0;
    pthread_mutex_unlock(&lock);
    return result;
}
