package com.example.sudosym

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.sudosym.databinding.ActivityBotsBinding
import com.example.sudosym.databinding.DialogTextInputBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

class BotsActivity : AppCompatActivity() {
    private lateinit var b: ActivityBotsBinding
    private val adapter = BotListAdapter(::showToken)
    private var bots = emptyList<OwnedBotDto>()
    private var createDialog: AlertDialog? = null
    private var tokenDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        b = ActivityBotsBinding.inflate(layoutInflater)
        setInsetContentView(b.root)
        setSupportActionBar(b.toolbar)
        setTitle(R.string.my_bots)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.adapter = adapter
        b.createBot.setOnClickListener { askBotName() }
        load()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onStop() {
        tokenDialog?.dismiss()
        super.onStop()
    }

    override fun onDestroy() {
        createDialog?.dismiss()
        super.onDestroy()
    }

    private fun load() {
        b.statusPanel.isVisible = false
        b.createBot.isVisible = false
        b.progress.isVisible = true
        lifecycleScope.launch {
            try {
                val authorization = Session.authorization(this@BotsActivity)
                if (authorization == null) {
                    requireLogin()
                    return@launch
                }
                showBots(Net.api.myBots(authorization))
            } catch (e: HttpException) {
                if (e.code() == 401) requireLogin()
                else showStatus(R.string.load_bots_failed, R.string.retry, ::load)
            } catch (_: IOException) {
                showStatus(R.string.load_bots_failed, R.string.retry, ::load)
            } finally {
                b.progress.isVisible = false
            }
        }
    }

    private fun showBots(list: List<OwnedBotDto>) {
        bots = list.sortedBy { it.username }
        adapter.submitList(bots)
        b.createBot.isVisible = true
        if (bots.isEmpty()) showStatus(R.string.no_bots)
        else b.statusPanel.isVisible = false
    }

    private fun showStatus(message: Int, actionLabel: Int? = null, action: (() -> Unit)? = null) {
        b.statusTitle.setText(message)
        b.emptyHint.isVisible = message == R.string.no_bots
        b.statusAction.isVisible = actionLabel != null
        if (actionLabel != null) b.statusAction.setText(actionLabel)
        b.statusAction.setOnClickListener { action?.invoke() }
        b.statusPanel.isVisible = true
    }

    private fun requireLogin() {
        Session.clearAuthorization(this)
        bots = emptyList()
        adapter.submitList(emptyList())
        b.createBot.isVisible = false
        showStatus(R.string.bot_login_required, R.string.sign_in_again) {
            Session.clear(this)
            startActivity(Intent(this, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
    }

    private fun askBotName() {
        val input = DialogTextInputBinding.inflate(layoutInflater)
        input.root.hint = getString(R.string.bot_username)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.new_bot)
            .setView(input.root)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.create, null)
            .show()
        createDialog = dialog
        dialog.setOnDismissListener { createDialog = null }

        val confirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        confirm.isEnabled = false
        input.input.doAfterTextChanged {
            input.root.error = null
            confirm.isEnabled = !it.isNullOrBlank()
        }
        confirm.setOnClickListener {
            val name = input.input.text.toString().trim()
            if (name.codePointCount(0, name.length) !in 1..64) {
                input.root.error = getString(R.string.bot_name_length)
            } else {
                createBot(dialog, input, name)
            }
        }
    }

    private fun createBot(dialog: AlertDialog, input: DialogTextInputBinding, name: String) {
        val confirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
        dialog.setCancelable(false)
        input.root.isEnabled = false
        confirm.isEnabled = false
        cancel.isEnabled = false
        lifecycleScope.launch {
            try {
                val authorization = Session.authorization(this@BotsActivity)
                if (authorization == null) {
                    dialog.dismiss()
                    requireLogin()
                    return@launch
                }
                val bot = Net.api.createBot(authorization, CreateBotRequest(name))
                showBots(bots.filterNot { it.id == bot.id } + bot)
                dialog.dismiss()
            } catch (e: HttpException) {
                when (e.code()) {
                    401 -> {
                        dialog.dismiss()
                        requireLogin()
                    }
                    409 -> input.root.error = getString(R.string.bot_name_taken)
                    422 -> input.root.error = getString(R.string.bot_name_length)
                    else -> input.root.error = getString(R.string.create_bot_failed)
                }
            } catch (_: IOException) {
                input.root.error = getString(R.string.create_bot_failed)
            } finally {
                if (dialog.isShowing) {
                    dialog.setCancelable(true)
                    input.root.isEnabled = true
                    confirm.isEnabled = true
                    cancel.isEnabled = true
                }
            }
        }
    }

    private fun showToken(bot: OwnedBotDto) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.bot_token_title, bot.username))
            .setMessage(bot.token)
            .setPositiveButton(R.string.close, null)
            .create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnDismissListener { tokenDialog = null }
        tokenDialog = dialog
        dialog.show()
        dialog.findViewById<TextView>(android.R.id.message)?.typeface = Typeface.MONOSPACE
    }
}
