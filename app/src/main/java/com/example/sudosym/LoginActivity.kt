package com.example.sudosym

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.sudosym.databinding.ActivityLoginBinding
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

class LoginActivity : AppCompatActivity() {
    private lateinit var b: ActivityLoginBinding
    private var registerMode = false

    private val localNetworkPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) toast(R.string.local_network_required)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensureLocalNetworkPermission()
        if (Session.userId(this) != null) {
            openChats()
            return
        }

        b = ActivityLoginBinding.inflate(layoutInflater)
        setInsetContentView(b.root)
        registerMode = savedInstanceState?.getBoolean("registerMode") ?: false
        updateMode()

        fields().forEach { field ->
            field.editText?.doAfterTextChanged { field.error = null }
        }
        b.tvToggle.setOnClickListener {
            registerMode = !registerMode
            updateMode()
        }
        b.btnSubmit.setOnClickListener { submit() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("registerMode", registerMode)
    }

    private fun fields() = listOf(
        b.usernameField, b.passwordField, b.firstNameField, b.lastNameField, b.emailField
    )

    private fun updateMode() {
        fields().forEach { it.error = null }
        b.registerFields.isVisible = registerMode
        b.btnSubmit.setText(if (registerMode) R.string.sign_up else R.string.sign_in)
        b.tvToggle.setText(if (registerMode) R.string.show_login else R.string.show_registration)
    }

    private fun validate(): Boolean {
        val activeFields = if (registerMode) fields() else fields().take(2)
        for (field in activeFields) {
            val text = field.editText?.text.toString()
            field.error = when {
                (if (field == b.passwordField) text.isEmpty() else text.isBlank()) ->
                    getString(R.string.required_field)
                field == b.emailField && !Patterns.EMAIL_ADDRESS.matcher(text.trim()).matches() ->
                    getString(R.string.invalid_email)
                else -> null
            }
        }
        val firstInvalid = activeFields.firstOrNull { it.error != null } ?: return true
        firstInvalid.editText?.requestFocus()
        return false
    }

    private fun submit() {
        if (!validate()) return
        if (needsLocalNetworkPermission()) {
            ensureLocalNetworkPermission()
            return
        }

        val username = b.etUsername.text.toString().trim()
        val password = b.etPassword.text.toString()
        setSubmitting(true)
        lifecycleScope.launch {
            try {
                if (registerMode) {
                    Net.api.register(
                        RegisterRequest(
                            username, b.etFirst.text.toString().trim(),
                            b.etSecond.text.toString().trim(),
                            b.etEmail.text.toString().trim(), password
                        )
                    )
                    registerMode = false
                    updateMode()
                }
                val session = Net.api.login(LoginRequest(username, password))
                if (Session.save(this@LoginActivity, session)) {
                    openChats()
                } else {
                    toast(R.string.save_session_failed)
                }
            } catch (e: HttpException) {
                if (e.code() == 401) {
                    b.passwordField.error = getString(R.string.invalid_credentials)
                } else {
                    Toast.makeText(
                        this@LoginActivity, getString(R.string.server_error, e.code()), Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: IOException) {
                toast(R.string.no_server_connection)
            } finally {
                setSubmitting(false)
            }
        }
    }

    private fun setSubmitting(submitting: Boolean) {
        b.loginProgress.isInvisible = !submitting
        b.btnSubmit.isEnabled = !submitting
        b.tvToggle.isEnabled = !submitting
        fields().forEach { it.isEnabled = !submitting }
    }

    private fun openChats() {
        startActivity(Intent(this, ChatListActivity::class.java))
        finish()
    }

    private fun needsLocalNetworkPermission(): Boolean =
        Build.VERSION.SDK_INT >= 37 &&
            checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) !=
            PackageManager.PERMISSION_GRANTED

    private fun ensureLocalNetworkPermission() {
        if (needsLocalNetworkPermission()) {
            localNetworkPermission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
