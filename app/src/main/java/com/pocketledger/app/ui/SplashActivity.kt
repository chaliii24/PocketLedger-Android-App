package com.pocketledger.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.pocketledger.app.databinding.ActivitySplashBinding
import com.pocketledger.app.ui.onboarding.OnboardingActivity
import com.pocketledger.app.util.Prefs
import java.util.concurrent.Executor

/**
 * Splash screen. If the user enabled the biometric lock, a fingerprint /
 * Face ID prompt must succeed before the dashboard opens. On the very first
 * launch it hands over to [OnboardingActivity] to collect the user's name.
 */
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private lateinit var executor: Executor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)
        executor = ContextCompat.getMainExecutor(this)

        binding.unlockButton.setOnClickListener { authenticateAndOpen() }

        // Brief splash, then authenticate if the lock is enabled.
        binding.root.postDelayed({
            if (Prefs.isBiometricEnabled(this) && canAuthenticate()) {
                authenticateAndOpen()
            } else {
                proceed()
            }
        }, SPLASH_DELAY_MS)
    }

    private fun canAuthenticate(): Boolean {
        val mgr = BiometricManager.from(this)
        return mgr.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun authenticateAndOpen() {
        binding.lockGroup.visibility = View.GONE

        val prompt = BiometricPrompt(
            this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    proceed()
                }

                override fun onAuthenticationError(
                    errorCode: Int, errString: CharSequence
                ) {
                    // Show the manual unlock button so the user isn't stuck.
                    binding.lockGroup.visibility = View.VISIBLE
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock PocketLedger")
            .setSubtitle("Authenticate to view your ledger")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        try {
            prompt.authenticate(info)
        } catch (e: Exception) {
            // No enrolment / broken biometrics — allow manual unlock.
            binding.lockGroup.visibility = View.VISIBLE
        }
    }

    /** First launch shows the name screen; afterwards go straight in. */
    private fun proceed() {
        if (Prefs.hasUserProfile(this)) {
            openMain()
        } else {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
        }
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    companion object {
        private const val SPLASH_DELAY_MS = 700L
    }
}
