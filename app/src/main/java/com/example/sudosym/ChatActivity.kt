package com.example.sudosym
// ChatActivity.kt
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.sudosym.databinding.ActivityChatBinding
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.view.Menu
import android.view.MenuItem
import retrofit2.HttpException

class ChatActivity : AppCompatActivity() {
    private lateinit var b: ActivityChatBinding
    private lateinit var adapter: MessageAdapter
    private lateinit var socket: ChatSocket
    private val items = mutableListOf<MessageDto>()
    private val names = mutableMapOf<String, String>()
    private var editingId: String? = null
    private lateinit var chatId: String
    private var botId: String? = null
    private var authorization: String? = null
    private var historyJob: Job? = null
    private var historyAfterSend: Job? = null
    private var historyAnchor: MessageDto? = null
    private var historyLoaded = false
    private var changesDuringHistory: MutableMap<String, MessageDto?>? = null
    private var scrollPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityChatBinding.inflate(layoutInflater)
        setInsetContentView(b.root)
        setSupportActionBar(b.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        chatId = intent.getStringExtra("chat_id")!!
        title = intent.getStringExtra("chat_name")
        botId = intent.getStringExtra("bot_id")
        val myId = Session.userId(this)!!

        adapter = MessageAdapter(myId, { names[it.ownerId] ?: "…" }, ::showActions)
        b.rvMessages.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        b.rvMessages.adapter = adapter

        b.btnSend.isEnabled = false
        lifecycleScope.launch {
            if (botId != null) {
                authorization = Session.authorization(this@ChatActivity)
                if (authorization == null) {
                    toast(getString(R.string.sign_in_again))
                    finish()
                    return@launch
                }
            }
            socket = ChatSocket(chatId, myId, authorization, ::refreshHistory, ::onEvent)
            socket.connect()
            refreshHistory()
            b.btnSend.isEnabled = true
        }

        b.btnSend.setOnClickListener {
            val text = b.etMessage.text.toString().trim()
            if (text.isEmpty()) return@setOnClickListener
            val id = editingId
            val queued = if (id == null) socket.create(text) else socket.update(id, text)
            if (!queued) {
                toast(getString(R.string.send_message_failed))
                return@setOnClickListener
            }
            editingId = null
            b.etMessage.text.clear()
            if (id == null) refreshHistoryAfterSend()
        }
    }

    private fun refreshHistoryAfterSend() {
        historyAfterSend?.cancel()
        historyAfterSend = lifecycleScope.launch {
            delay(SEND_SYNC_DELAY_MS)
            historyJob?.join()
            refreshHistory()
        }
    }

    private fun refreshHistory() {
        historyJob?.cancel()
        val liveChanges = mutableMapOf<String, MessageDto?>()
        changesDuringHistory = liveChanges
        historyJob = lifecycleScope.launch {
            try {
                val latest = !historyLoaded
                var anchor = historyAnchor
                val history = mutableListOf<MessageDto>()
                do {
                    val page = Net.api.history(
                        chatId, HISTORY_PAGE_SIZE, latest, anchor?.timeSended, anchor?.id,
                        authorization
                    )
                    if (page.isNotEmpty() && page.last().id == anchor?.id) break
                    history += page
                    anchor = page.lastOrNull() ?: anchor
                } while (!latest && page.size == HISTORY_PAGE_SIZE)

                val knownIds = items.mapTo(mutableSetOf()) { it.id }
                val recovered = history.mapNotNull { message ->
                    if (!knownIds.add(message.id)) null
                    else if (message.id in liveChanges) liveChanges[message.id]
                    else message
                }
                historyLoaded = true
                historyAnchor = anchor
                if (recovered.isNotEmpty()) {
                    items.addAll(recovered)
                    render(scroll = true)
                    resolveNames()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(getString(R.string.load_messages_failed))
            } finally {
                if (changesDuringHistory === liveChanges) changesDuringHistory = null
            }
        }
    }

    // Свои сообщения тоже приходят через "created", поэтому локально их не добавляем
    private fun onEvent(action: String, data: JsonObject?) {
        when (action) {
            "created" -> {
                val m = Gson().fromJson(data, MessageDto::class.java)
                if (items.none { it.id == m.id }) items += m
            }
            "updated" -> {
                val m = Gson().fromJson(data, MessageDto::class.java)
                changesDuringHistory?.set(m.id, m)
                val i = items.indexOfFirst { it.id == m.id }
                if (i >= 0) items[i] = m
            }
            "deleted" -> {
                val id = data!!["message_id"].asString
                changesDuringHistory?.set(id, null)
                items.removeAll { it.id == id }
            }
            "error" -> { toast(getString(R.string.message_action_failed)); return }
            else -> return
        }
        render(scroll = action == "created")
        resolveNames()
    }

    private fun render(scroll: Boolean) {
        scrollPending = scrollPending || scroll
        // The server returns UTC timestamps, with an optional fractional part before Z.
        val ordered = items.sortedWith(compareBy({ it.timeSended.removeSuffix("Z") }, { it.id }))
        adapter.submitList(chatItems(this, ordered)) {
            if (scrollPending && adapter.itemCount > 0) {
                b.rvMessages.scrollToPosition(adapter.itemCount - 1)
            }
            scrollPending = false
        }
    }

    // В сообщении только owner_id, имя подгружаем отдельно и кэшируем
    private fun resolveNames() {
        val missing = items.filter { it.ownerId !in names }.distinctBy { it.ownerId }
        if (missing.isEmpty()) return
        lifecycleScope.launch {
            for (m in missing) {
                names[m.ownerId] = try {
                    if (m.isBot) Net.api.bot(m.ownerId).username else Net.api.user(m.ownerId).username
                } catch (e: Exception) { "?" }
            }
            adapter.notifyDataSetChanged()
        }
    }

    private fun showActions(m: MessageDto) {
        MaterialAlertDialogBuilder(this)
            .setItems(arrayOf(getString(R.string.edit), getString(R.string.delete))) { _, which ->
                if (which == 0) {
                    editingId = m.id
                    b.etMessage.setText(m.content)
                    b.etMessage.setSelection(m.content.length)
                } else if (!socket.delete(m.id)) {
                    toast(getString(R.string.delete_message_failed))
                }
            }
            .show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private companion object {
        const val HISTORY_PAGE_SIZE = 100
        const val SEND_SYNC_DELAY_MS = 2000L
    }

    override fun onResume() {
        super.onResume()
        // После возврата из фона переподключаемся, если сокет успел упасть
        if (::socket.isInitialized) socket.connect()
    }

    override fun onDestroy() {
        if (::socket.isInitialized) socket.close()
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (botId == null) menuInflater.inflate(R.menu.menu_chat, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.action_add_user -> {
                showAddUserDialog()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showAddUserDialog() {
        showTextInputDialog(R.string.add_member_title, R.string.username, R.string.add) {
            addUserByUsername(it)
        }
    }

    private fun addUserByUsername(username: String) = lifecycleScope.launch {
        try {
            val targetUser = Net.api.userByUsername(username)
            val response = Net.api.addUser(chatId, targetUser.id)
            if (response.isSuccessful) {
                names[targetUser.id] = targetUser.username
                adapter.notifyDataSetChanged()
                toast(getString(R.string.member_added, targetUser.username))
            } else {
                toast(getString(R.string.add_member_failed, response.code()))
            }
        } catch (e: HttpException) {
            toast(if (e.code() == 404) getString(R.string.user_not_found)
                else getString(R.string.server_error, e.code()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast(getString(R.string.no_server_connection))
        }
    }
}
