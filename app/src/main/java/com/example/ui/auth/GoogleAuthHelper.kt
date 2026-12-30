package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import java.security.MessageDigest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.data.remote.FirebaseSafeAccess
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "Auth"
private const val PENDING_AUTH_TIMEOUT_MS = 10_000L

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun getWebClientId(context: Context): String? {
    return try {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) {
            Log.e(TAG, "default_web_client_id missing from resources")
            return null
        }
        context.getString(resId).takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.e(TAG, "default_web_client_id missing from resources", e)
        null
    }
}

/**
 * Pure-Kotlin Gujarati formatter showing clear user-friendly explanations plus the exact Firebase/Android error code.
 * Safe for JVM unit tests.
 */
fun formatAuthErrorGujarati(errorCode: String, rawMessage: String = ""): String {
    val code = errorCode.trim().ifBlank { "UNKNOWN_ERROR" }
    val lower = "$code $rawMessage".lowercase()
    return when {
        "unauthorized-domain" in lower || "error_unauthorized_domain" in lower ->
            "આ ડોમેન/એપ Firebase Auth માં મંજૂર નથી [$code]. Firebase Authorized Domains ચકાસો અથવા તરત જ '4-digit PIN લોગિન' વાપરો."
        "network-request-failed" in lower || "error_network_request_failed" in lower || "network" in lower ->
            "ઇન્ટરનેટ/નેટવર્ક કનેક્શન ઉપલબ્ધ નથી [$code]. જંગલ વિસ્તારમાં કામ ચાલુ રાખવા '4-digit PIN લોગિન' વાપરો (તમારો ડેટા સુરક્ષિત રહેશે)."
        "operation-not-allowed" in lower || "error_operation_not_allowed" in lower ->
            "Firebase Console માં આ Sign-In પદ્ધતિ બંધ છે [$code]. વનપાલ/એડમિનને Authentication > Sign-in method ચકાસવા જણાવો અથવા '4-digit PIN લોગિન' વાપરો."
        "invalid_cert_hash" in lower || "invalid-cert-hash" in lower || "package certificate hash" in lower || "developer_error" in lower || "10:" in lower || "sha-1" in lower || "reauthentication" in lower ->
            "આ APK નું Signing Certificate (SHA-1 / SHA-256) Firebase Console માં ઉમેરેલું નથી [$code]. નીચેથી 'Copy SHA-1' અને 'Copy SHA-256' કરીને Firebase Console માં ઉમેરી દો — અથવા તરત જ '4-digit PIN લોગિન' વાપરો."
        "user-disabled" in lower || "error_user_disabled" in lower ->
            "આ Gmail ખાતું નિષ્ક્રિય (Disabled) કરવામાં આવ્યું છે [$code]. એડમિનનો સંપર્ક કરો."
        "get_credential_cancelled" in lower || "web_context_canceled" in lower || "canceled" in lower || "cancelled" in lower ->
            "Google લોગિન વિન્ડો બંધ થઈ અથવા રદ થઈ [$code]. નીચે 'બ્રાઉઝર દ્વારા Google લોગિન' અજમાવો અથવા તરત જ '4-digit PIN લોગિન' વાપરો."
        "web_context_already_presented" in lower ->
            "Google લોગિન વિન્ડો પહેલેથી ખુલ્લી છે [$code]. કૃપા કરીને થોડી રાહ જુઓ."
        "internal-error" in lower || "error_internal_error" in lower ->
            "Firebase/Google Play Services ની આંતરિક ભૂલ આવી [$code]. '4-digit PIN લોગિન' થી તરત જ એપ શરૂ કરી શકાય છે."
        "no_credential" in lower ->
            "આ ફોનમાં કોઈ Google (Gmail) ખાતું ઉપલબ્ધ નથી [$code]. ફોન Settings > Accounts માં Gmail ઉમેરો અથવા '4-digit PIN લોગિન' વાપરો."
        "firebase_not_initialized" in lower ->
            "Firebase કન્ફિગરેશન ઉપલબ્ધ નથી [$code]. '4-digit PIN લોગિન' વડે તમામ સુવિધાઓ ઓફલાઇન વાપરો."
        else -> {
            val detail = rawMessage.takeIf { it.isNotBlank() && it != code }?.take(140)
            if (detail != null) {
                "Google લોગિન નિષ્ફળ ગયું [$code]: $detail"
            } else {
                "Google લોગિન નિષ્ફળ ગયું [$code]. 'બ્રાઉઝર દ્વારા Google લોગિન' અથવા '4-digit PIN લોગિન' વાપરો."
            }
        }
    }
}

/**
 * Clear Gujarati error formatter that ALWAYS preserves the exact error.code and error.message
 * so authentication failures can be diagnosed immediately on device.
 */
fun formatSimpleGmailErrorGujarati(errorCode: String, rawMessage: String = ""): String {
    val code = errorCode.trim().ifBlank { "UNKNOWN_ERROR" }
    val detail = rawMessage.trim().takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }?.take(220)
    val lower = "$code $rawMessage".lowercase()
    val explanation = when {
        "network" in lower ->
            "ઇન્ટરનેટ કનેક્શન ઉપલબ્ધ નથી. નેટવર્ક ચકાસીને ફરી પ્રયાસ કરો."
        "invalid_cert_hash" in lower || "invalid-cert-hash" in lower || "certificate" in lower || "developer_error" in lower || "developer console" in lower || "28444" in lower || "10:" in lower || "sha-1" in lower || "reauth" in lower || "provider_config" in lower ->
            "આ APK નું SHA-1 / SHA-256 Firebase Console (khodiyarroundfieldapp) માં મેચ થતું નથી. નીચેથી SHA-1 અને SHA-256 કોપી કરીને ઉમેરો."
        "unauthorized-domain" in lower || "unauthorized_domain" in lower ->
            "આ ડોમેન/એપ Firebase Authorized Domains માં ઉમેરેલું નથી."
        "operation-not-allowed" in lower || "operation_not_allowed" in lower ->
            "Firebase Console માં Google Sign-In પદ્ધતિ ચાલુ નથી."
        "no_credential" in lower ->
            "આ ફોનમાં કોઈ Gmail એકાઉન્ટ મળ્યું નથી. ફોનના Settings > Accounts માં Gmail ઉમેરો."
        "user-disabled" in lower || "user_disabled" in lower ->
            "આ Gmail ખાતું નિષ્ક્રિય (Disabled) છે. અધિકારીનો સંપર્ક કરો."
        "get_credential_cancelled" in lower || "canceled" in lower || "cancelled" in lower ->
            "Gmail એકાઉન્ટ પસંદ કર્યા પછી Google એ લોગિન બંધ કર્યું (મોટે ભાગે SHA-1 / SHA-256 મેચ ન થવાને કારણે). નીચેથી SHA-1 અને SHA-256 કોપી કરીને Firebase Console માં ઉમેરો."
        "firebase_not_initialized" in lower ->
            "Firebase કન્ફિગરેશન (google-services.json) લોડ થયું નથી."
        "popup-blocked" in lower || "popup_blocked" in lower ->
            "પોપ-અપ બ્લોક થયું છે. નીચેના બ્રાઉઝર લોગિન બટનથી પ્રયાસ કરો."
        else ->
            "Google (Gmail) લોગિન નિષ્ક્રિય/નિષ્ફળ ગયું."
    }
    return if (detail != null) {
        "$explanation\n[$code] $detail"
    } else {
        "$explanation\n[$code]"
    }
}

private fun buildGoogleOAuthProvider(): OAuthProvider {
    return OAuthProvider.newBuilder("google.com")
        .setScopes(listOf("email", "profile"))
        .addCustomParameter("prompt", "select_account")
        .build()
}

/**
 * Checks locally persisted Firebase session (Android SDK persists auth state on disk automatically)
 * and resolves any pending browser/redirect OAuth result with timeout safety so startup never hangs.
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    onAuthError: (String) -> Unit = {},
    scope: CoroutineScope
) {
    val auth = FirebaseSafeAccess.authOrNull(context)
    if (auth == null) {
        onUnauthenticated()
        return
    }

    // 1. Persisted session across app close/reopen
    if (auth.currentUser != null) {
        Log.d(TAG, "Existing Firebase session restored for ${auth.currentUser?.email}")
        onAuthSuccess()
        return
    }

    // 2. Pending result returning from Firebase OAuth browser/redirect flow
    val pendingTask = auth.pendingAuthResult
    if (pendingTask != null) {
        scope.launch {
            try {
                val result = withTimeoutOrNull(PENDING_AUTH_TIMEOUT_MS) { pendingTask.await() }
                if (result != null || auth.currentUser != null) {
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseAuthException) {
                Log.e(TAG, "Pending redirect auth failed (${e.errorCode}): ${e.message}", e)
                onAuthError(formatAuthErrorGujarati(e.errorCode, e.localizedMessage.orEmpty()))
                onUnauthenticated()
            } catch (e: FirebaseNetworkException) {
                onAuthError(formatAuthErrorGujarati("ERROR_NETWORK_REQUEST_FAILED", e.localizedMessage.orEmpty()))
                onUnauthenticated()
            } catch (e: Exception) {
                Log.e(TAG, "Pending redirect auth failed", e)
                onAuthError(formatAuthErrorGujarati(e.javaClass.simpleName, e.localizedMessage.orEmpty()))
                onUnauthenticated()
            }
        }
        return
    }

    // Keep startup instant with zero blocking dialog; user sees the clean Gmail login screen immediately.
    onUnauthenticated()
}

/**
 * Interactive Google Sign-In using Jetpack Credential Manager (one credential option per request).
 * Automatically falls back to GetGoogleIdOption and then Firebase browser/Custom-Tab OAuth Redirect
 * when Credential Manager is unsupported or unavailable.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (diagnosticMessage: String?) -> Unit = {},
    onRedirectFallbackStarted: () -> Unit = {},
    allowBrowserFallback: Boolean = false
) {
    val auth = FirebaseSafeAccess.authOrNull(context)
    if (auth == null) {
        onAuthError(formatSimpleGmailErrorGujarati("FIREBASE_NOT_INITIALIZED", "google-services.json મળ્યું નથી."))
        return
    }
    if (auth.currentUser != null) {
        onAuthSuccess()
        return
    }

    val activity = context.findActivity()
    if (activity == null) {
        onAuthError(formatSimpleGmailErrorGujarati("NO_ACTIVITY", "માન્ય Activity મળી નથી."))
        return
    }

    val clientId = getWebClientId(context)
    scope.launch {
        if (clientId != null) {
            // Tier 1: Interactive GetSignInWithGoogleOption (single option per request for API 36 safety)
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val primaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            try {
                val cred = try {
                    credentialManager.getCredential(activity, primaryRequest).credential
                } catch (primaryEx: NoCredentialException) {
                    Log.w(TAG, "Primary Sign-In had no credential, trying GetGoogleIdOption", primaryEx)
                    // Tier 2: Separate single-option request
                    val fallbackOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(clientId)
                        .setAutoSelectEnabled(false)
                        .build()
                    val fallbackRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(fallbackOption)
                        .build()
                    credentialManager.getCredential(activity, fallbackRequest).credential
                }

                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                    return@launch
                } else {
                    Log.w(TAG, "Unexpected credential type: ${cred.type}")
                    if (!allowBrowserFallback) {
                        onAuthError(
                            formatSimpleGmailErrorGujarati(
                                "UNEXPECTED_CREDENTIAL",
                                "Type: ${cred.type}"
                            )
                        )
                        return@launch
                    }
                }
            } catch (e: GetCredentialCancellationException) {
                val baseDetail = e.errorMessage?.toString().orEmpty().ifBlank { e.localizedMessage.orEmpty() }
                val causeDetail = e.cause?.localizedMessage.orEmpty()
                val fullDetail = listOf(baseDetail, causeDetail).filter { it.isNotBlank() }.distinct().joinToString(" | ")
                Log.w(TAG, "Google Sign-In cancelled/rejected: type=${e.type} msg=$fullDetail", e)
                val msg = formatSimpleGmailErrorGujarati("GET_CREDENTIAL_CANCELLED", fullDetail)
                onAuthCancelled(msg)
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseAuthException) {
                val detail = e.localizedMessage.orEmpty().ifBlank { e.message.orEmpty() }
                Log.e(TAG, "FirebaseAuth error (${e.errorCode}): $detail", e)
                onAuthError(formatSimpleGmailErrorGujarati(e.errorCode, detail))
                return@launch
            } catch (e: FirebaseNetworkException) {
                val detail = e.localizedMessage.orEmpty().ifBlank { e.message.orEmpty() }
                Log.e(TAG, "Network error during Google Sign-In: $detail", e)
                onAuthError(formatSimpleGmailErrorGujarati("ERROR_NETWORK_REQUEST_FAILED", detail))
                return@launch
            } catch (e: GetCredentialException) {
                val errorCode = when (e) {
                    is NoCredentialException -> "NO_CREDENTIAL"
                    is GetCredentialUnsupportedException -> "UNSUPPORTED_CREDENTIAL_MANAGER"
                    is GetCredentialProviderConfigurationException -> "PROVIDER_CONFIG_ERROR"
                    else -> e.type.substringAfterLast('.').ifBlank { e.javaClass.simpleName }
                }
                val baseDetail = e.errorMessage?.toString().orEmpty().ifBlank { e.localizedMessage.orEmpty() }
                val causeDetail = e.cause?.localizedMessage.orEmpty()
                val fullDetail = listOf(baseDetail, causeDetail).filter { it.isNotBlank() }.distinct().joinToString(" | ")
                Log.e(TAG, "Credential Manager error ($errorCode / ${e.type}): $fullDetail", e)
                if (!allowBrowserFallback) {
                    onAuthError(formatSimpleGmailErrorGujarati(errorCode, fullDetail))
                    return@launch
                }
            } catch (e: Exception) {
                val errorCode = e.javaClass.simpleName
                val baseDetail = e.localizedMessage.orEmpty().ifBlank { e.message.orEmpty() }
                val causeDetail = e.cause?.localizedMessage.orEmpty()
                val fullDetail = listOf(baseDetail, causeDetail).filter { it.isNotBlank() }.distinct().joinToString(" | ")
                Log.e(TAG, "Sign-in exception ($errorCode): $fullDetail", e)
                if (!allowBrowserFallback) {
                    onAuthError(formatSimpleGmailErrorGujarati(errorCode, fullDetail))
                    return@launch
                }
            }
        } else {
            Log.e(TAG, "default_web_client_id missing from resources")
            if (!allowBrowserFallback) {
                onAuthError(
                    formatSimpleGmailErrorGujarati(
                        "MISSING_WEB_CLIENT_ID",
                        "default_web_client_id (client_type 3) google-services.json માં ઉપલબ્ધ નથી."
                    )
                )
                return@launch
            }
        }

        if (allowBrowserFallback) {
            startGoogleOAuthRedirectFallback(
                auth = auth,
                activity = activity,
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = {
                    onAuthCancelled(formatSimpleGmailErrorGujarati("WEB_CONTEXT_CANCELED", "બ્રાઉઝર લોગિન રદ થયું."))
                },
                onRedirectFallbackStarted = onRedirectFallbackStarted
            )
        }
    }
}

/**
 * Direct browser/Custom-Tab Google OAuth launch (useful when Credential Manager is cancelled or blocked by APK/emulator config).
 */
fun onGoogleBrowserRedirectClicked(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: (String?) -> Unit = {},
    scope: CoroutineScope,
    onRedirectFallbackStarted: () -> Unit = {}
) {
    val auth = FirebaseSafeAccess.authOrNull(context)
    if (auth == null) {
        onAuthError(formatSimpleGmailErrorGujarati("FIREBASE_NOT_INITIALIZED", "google-services.json ઉપલબ્ધ નથી."))
        return
    }
    if (auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError(formatSimpleGmailErrorGujarati("NO_ACTIVITY", "બ્રાઉઝર લોગિન ખોલવા માટે માન્ય Activity ઉપલબ્ધ નથી."))
        return
    }
    scope.launch {
        startGoogleOAuthRedirectFallback(
            auth = auth,
            activity = activity,
            onAuthSuccess = onAuthSuccess,
            onAuthError = onAuthError,
            onAuthCancelled = { onAuthCancelled(formatSimpleGmailErrorGujarati("WEB_CONTEXT_CANCELED", "બ્રાઉઝર લોગિન રદ થયું.")) },
            onRedirectFallbackStarted = onRedirectFallbackStarted
        )
    }
}

private suspend fun startGoogleOAuthRedirectFallback(
    auth: FirebaseAuth,
    activity: Activity,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit,
    onRedirectFallbackStarted: () -> Unit
) {
    try {
        onRedirectFallbackStarted()
        val provider = buildGoogleOAuthProvider()
        auth.startActivityForSignInWithProvider(activity, provider).await()
        onAuthSuccess()
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthException) {
        val code = e.errorCode
        if (code.equals("ERROR_WEB_CONTEXT_CANCELED", ignoreCase = true)) {
            onAuthCancelled()
        } else {
            val detail = e.localizedMessage.orEmpty().ifBlank { e.message.orEmpty() }
            Log.e(TAG, "OAuth redirect FirebaseAuthException ($code): $detail", e)
            onAuthError(formatSimpleGmailErrorGujarati(code, detail))
        }
    } catch (e: FirebaseNetworkException) {
        val detail = e.localizedMessage.orEmpty().ifBlank { e.message.orEmpty() }
        Log.e(TAG, "OAuth redirect network failure: $detail", e)
        onAuthError(formatSimpleGmailErrorGujarati("ERROR_NETWORK_REQUEST_FAILED", detail))
    } catch (e: Exception) {
        val raw = e.localizedMessage.orEmpty().ifBlank { e.message.orEmpty() }
        Log.e(TAG, "OAuth redirect fallback failed: $raw", e)
        if (raw.contains("canceled", ignoreCase = true) || raw.contains("cancelled", ignoreCase = true)) {
            onAuthCancelled()
        } else {
            onAuthError(formatSimpleGmailErrorGujarati(e.javaClass.simpleName, raw))
        }
    }
}

/**
 * Runtime APK signing certificate info so users can permanently fix ERROR_INVALID_CERT_HASH
 * when running a release/re-signed APK on a physical phone.
 */
data class AppCertificateInfo(
    val packageName: String,
    val sha1: String,
    val sha256: String
) {
    val matchesContainerDebugKey: Boolean
        get() = sha1.equals(REGISTERED_DEBUG_SHA1, ignoreCase = true)

    val matchesGoogleServicesJson: Boolean
        get() = sha1.replace(":", "").equals(GOOGLE_SERVICES_REGISTERED_SHA1.replace(":", ""), ignoreCase = true)

    companion object {
        const val REGISTERED_DEBUG_SHA1 = "55:34:69:D5:F8:60:E7:3A:69:71:39:6C:39:F9:FC:5B:27:0E:8C:EB"
        const val GOOGLE_SERVICES_REGISTERED_SHA1 = "B5:70:7C:6D:01:E1:42:ED:87:A1:AC:77:A6:4F:F7:EB:23:2E:82:82"
        const val FIREBASE_PROJECT_ID = "khodiyarroundfieldapp"
    }
}

fun formatDigestHex(bytes: ByteArray): String =
    bytes.joinToString(":") { "%02X".format(it) }

fun isCertificateMismatchError(errorMessage: String?): Boolean {
    if (errorMessage.isNullOrBlank()) return false
    val lower = errorMessage.lowercase()
    return "invalid_cert_hash" in lower ||
        "cert_hash" in lower ||
        "certificate" in lower ||
        "sha-1" in lower ||
        "sha-256" in lower ||
        "developer_error" in lower ||
        "developer console" in lower ||
        "28444" in lower ||
        "10:" in lower ||
        "16:" in lower ||
        "reauth" in lower ||
        "provider_config" in lower ||
        "get_credential_cancelled" in lower ||
        "unauthorized-domain" in lower
}

@Suppress("DEPRECATION")
fun getInstalledAppFingerprints(context: Context): AppCertificateInfo? {
    return try {
        val pm = context.packageManager
        val pkg = context.packageName
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val pkgInfo = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = pkgInfo.signingInfo
            val sig = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners.firstOrNull()
            } else {
                signingInfo?.signingCertificateHistory?.firstOrNull()
            }
            sig?.toByteArray()
        } else {
            val pkgInfo = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        }
        if (certBytes == null) return null
        val sha1 = formatDigestHex(MessageDigest.getInstance("SHA-1").digest(certBytes))
        val sha256 = formatDigestHex(MessageDigest.getInstance("SHA-256").digest(certBytes))
        AppCertificateInfo(packageName = pkg, sha1 = sha1, sha256 = sha256)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to read installed APK certificate fingerprints", e)
        null
    }
}

/**
 * Pure-Kotlin PIN validation helper (safe for JVM unit tests).
 */
fun validatePinLoginInput(
    pin: String,
    confirmPin: String,
    hasExistingPin: Boolean
): String? {
    val cleanPin = pin.filter(Char::isDigit)
    return when {
        cleanPin.length != 4 -> "કૃપા કરીને બરાબર 4 અંકનો PIN દાખલ કરો."
        !hasExistingPin && cleanPin != confirmPin.filter(Char::isDigit) -> "બંને PIN મેળ ખાતા નથી. ફરીથી દાખલ કરો."
        else -> null
    }
}

fun performSignOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onBeforeSignOut: suspend () -> Unit = {},
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                onBeforeSignOut()
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                FirebaseSafeAccess.authOrNullNoContext()?.signOut()
                onSignOutComplete()
            }
        }
    }
}
