package com.pocketledger.app.ui.onboarding

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.pocketledger.app.databinding.ActivityOnboardingBinding
import com.pocketledger.app.ui.MainActivity
import com.pocketledger.app.util.Prefs

/**
 * First-launch screen: asks for the user's name before the dashboard opens.
 * The name is only used to greet them on the Home screen.
 */
class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.continueButton.isEnabled = false

        binding.nameInput.doAfterTextChanged { text ->
            val length = text?.length ?: 0
            binding.counter.text = "$length/${MAX_NAME_LENGTH}"
            binding.continueButton.isEnabled = (text?.toString()?.trim()?.length ?: 0) >= MIN_NAME_LENGTH
        }

        binding.backButton.setOnClickListener { skip() }
        binding.continueButton.setOnClickListener { saveAndContinue() }

        // Open the keyboard straight away — the field is the whole point here.
        binding.nameInput.requestFocus()
        WindowCompat.getInsetsController(window, binding.root)
            .show(WindowInsetsCompat.Type.ime())
    }

    private fun saveAndContinue() {
        val name = binding.nameInput.text?.toString()?.trim().orEmpty()
        if (name.length < MIN_NAME_LENGTH) {
            binding.helperText.text = "Please enter at least $MIN_NAME_LENGTH characters"
            binding.helperText.setTextColor(getColor(com.pocketledger.app.R.color.red))
            return
        }
        Prefs.setUserName(this, name)
        openMain()
    }

    /** Back / skip: mark the prompt as answered so it never comes back. */
    private fun skip() {
        Prefs.setUserName(this, null)
        openMain()
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    companion object {
        private const val MIN_NAME_LENGTH = 2
        private const val MAX_NAME_LENGTH = 30
    }
}
