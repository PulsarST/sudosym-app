package com.example.sudosym

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.sudosym.databinding.ActivityChatListBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ChatListActivity : AppCompatActivity() {
    private lateinit var b: ActivityChatListBinding
    private lateinit var myId: String
    private val adapter = ChatListAdapter(::openChat)
    private var chats = emptyList<ChatDto>()
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        myId = Session.userId(this) ?: run {
            finish()
            return
        }
        b = ActivityChatListBinding.inflate(layoutInflater)
        setInsetContentView(b.root)
        setSupportActionBar(b.toolbar)
        setTitle(R.string.chats)
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.adapter = adapter
        b.retry.setOnClickListener { refreshRequests.trySend(Unit) }
        b.fab.setOnClickListener {
            showTextInputDialog(R.string.new_chat, R.string.chat_name, R.string.create) {
                createChat(it)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                refreshRequests.tryReceive()
                val authorization = Session.authorization(this@ChatListActivity)
                var immediate = true
                while (isActive) {
                    load(authorization, showProgress = immediate)
                    immediate = withTimeoutOrNull(REFRESH_INTERVAL_MS) {
                        refreshRequests.receive()
                    } != null
                }
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_chat_list, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_my_bots) {
            startActivity(Intent(this, BotsActivity::class.java))
            return true
        }
        if (item.itemId == R.id.action_about) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.about_app)
                .setMessage(R.string.about_app_message)
                .setPositiveButton(R.string.close, null)
                .show()
            return true
        }
        if (item.itemId != R.id.action_sign_out) return super.onOptionsItemSelected(item)
        Session.clear(this)
        startActivity(Intent(this, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        return true
    }

    private fun openChat(chat: ChatDto) {
        startActivity(Intent(this, ChatActivity::class.java)
            .putExtra("chat_id", chat.id)
            .putExtra("chat_name", chat.name)
            .putExtra("bot_id", chat.botId))
    }

    private suspend fun load(authorization: String?, showProgress: Boolean) {
        if (showProgress && chats.isEmpty()) {
            b.statusPanel.isVisible = false
            b.progress.isVisible = true
        }
        try {
            val latest = Net.api.myChats(myId, authorization)
            if (latest != chats) {
                chats = latest
                adapter.submitList(latest)
            }
            if (latest.isEmpty()) showStatus(failed = false)
            else b.statusPanel.isVisible = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (chats.isEmpty()) showStatus(failed = true)
            else if (showProgress) toast(R.string.load_chats_failed)
        } finally {
            b.progress.isVisible = false
        }
    }

    private fun showStatus(failed: Boolean) {
        b.statusTitle.setText(if (failed) R.string.load_chats_failed else R.string.no_chats)
        b.emptyHint.isVisible = !failed
        b.retry.isVisible = failed
        b.statusPanel.isVisible = true
    }

    private fun createChat(name: String) {
        b.fab.isEnabled = false
        lifecycleScope.launch {
            try {
                val chat = Net.api.createChat(CreateChatRequest(name))
                if (Net.api.addUser(chat.id, myId).isSuccessful) refreshRequests.trySend(Unit)
                else toast(R.string.create_chat_failed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(R.string.create_chat_failed)
            } finally {
                b.fab.isEnabled = true
            }
        }
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private companion object {
        const val REFRESH_INTERVAL_MS = 3000L
    }
}
