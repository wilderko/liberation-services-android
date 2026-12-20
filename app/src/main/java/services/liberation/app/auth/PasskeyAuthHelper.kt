package services.liberation.app.auth

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

sealed class PasskeySignInOutcome {
    data class Success(val assertionJson: String) : PasskeySignInOutcome()
    data object Cancelled : PasskeySignInOutcome()
    data class NoProviderOrNoCredential(val reason: String) : PasskeySignInOutcome()
    data class Error(val message: String) : PasskeySignInOutcome()
}

data class PkceRequest(
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String,
)

object PasskeyAuthHelper {
    /**
     * Generates an RFC 7636 PKCE S256 verifier/challenge pair and CSRF state token.
     * Uses java.util.Base64 (API 26+) so it is directly unit-testable on the JVM.
     */
    fun generatePkceRequest(): PkceRequest {
        val rng = SecureRandom()
        val verifierBytes = ByteArray(32).also(rng::nextBytes)
        val stateBytes = ByteArray(24).also(rng::nextBytes)
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val verifier = encoder.encodeToString(verifierBytes)
        val challenge = computeS256Challenge(verifier)
        val state = encoder.encodeToString(stateBytes)
        return PkceRequest(
            codeVerifier = verifier,
            codeChallenge = challenge,
            state = state,
        )
    }

    fun computeS256Challenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    /**
     * Requests a passkey assertion from Android's Credential Manager framework.
     * Works natively on Android 14+ (including GrapheneOS) with third-party passkey
     * providers such as Bitwarden, KeePassDX, Proton Pass, and 1Password — with zero
     * Google Play Services dependency.
     */
    suspend fun requestNativePasskey(
        activity: Activity,
        publicKeyRequestJson: String,
    ): PasskeySignInOutcome {
        return try {
            val manager = CredentialManager.create(activity)
            val option = GetPublicKeyCredentialOption(requestJson = publicKeyRequestJson)
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val result = manager.getCredential(context = activity, request = request)
            val cred = result.credential
            if (cred is PublicKeyCredential && cred.authenticationResponseJson.isNotBlank()) {
                PasskeySignInOutcome.Success(cred.authenticationResponseJson)
            } else {
                PasskeySignInOutcome.Error("Unexpected credential returned by device.")
            }
        } catch (_: GetCredentialCancellationException) {
            PasskeySignInOutcome.Cancelled
        } catch (_: NoCredentialException) {
            PasskeySignInOutcome.NoProviderOrNoCredential(
                "No passkey for liberation.services was found in your Android credential provider. " +
                    "If your passkey is stored in your browser or on a hardware security key, use 'Sign in via Browser'."
            )
        } catch (_: GetCredentialProviderConfigurationException) {
            PasskeySignInOutcome.NoProviderOrNoCredential(
                "No Android passkey provider is active on this device. " +
                    "Enable a passkey provider in Android Settings or use 'Sign in via Browser'."
            )
        } catch (_: GetCredentialUnsupportedException) {
            PasskeySignInOutcome.NoProviderOrNoCredential(
                "Native passkeys require Android 14+ with a credential provider. Use 'Sign in via Browser' instead."
            )
        } catch (exc: GetPublicKeyCredentialDomException) {
            val detail = exc.message.orEmpty()
            if (detail.contains("NotAllowedError", ignoreCase = true) ||
                detail.contains("cancelled", ignoreCase = true)
            ) {
                PasskeySignInOutcome.Cancelled
            } else {
                PasskeySignInOutcome.NoProviderOrNoCredential(
                    detail.ifBlank { "Passkey verification could not complete natively. Try 'Sign in via Browser'." }
                )
            }
        } catch (exc: GetCredentialException) {
            PasskeySignInOutcome.NoProviderOrNoCredential(
                exc.message ?: "Passkey provider unavailable. Try 'Sign in via Browser'."
            )
        } catch (exc: Exception) {
            PasskeySignInOutcome.Error(exc.message ?: "Passkey sign-in failed.")
        }
    }
}
