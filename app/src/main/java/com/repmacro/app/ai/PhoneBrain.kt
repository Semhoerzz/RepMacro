package com.repmacro.app.ai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.tool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File

/** A model that runs on the phone itself, through Google's LiteRT-LM. Nothing leaves the phone, except search words the user allows. */
class PhoneBrain(private val model: File, private val cache: File) : Brain {
    private val lock = Mutex()
    private var engine: Engine? = null
    private var talk: Conversation? = null
    /** What [talk] has already read. Reading is slow, so it carries on as long as that still fits. */
    private var about = ""
    private var read = emptyList<String>()
    private var tools = emptyList<Tool>()
    private var calls = 0
    /** Tools that are busy, so that Stop also stops those. */
    private var work = Job()

    override suspend fun answer(about: String, chat: List<Turn>, tools: List<Tool>, onText: (String) -> Unit): String = lock.withLock {
        withContext(Dispatchers.IO) {
            this@PhoneBrain.tools = tools
            calls = 0
            work = Job()
            val before = chat.dropLast(1).filter { it.text.isNotBlank() }
            try {
                val e = engine ?: start().also { engine = it }
                val c = talk?.takeIf { this@PhoneBrain.about == about && read == before.map { t -> t.text } && it.getTokenCount() < ROOM } ?: run {
                    talk?.close()
                    talk = null
                    e.createConversation(ConversationConfig(
                        systemInstruction = Contents.of(about),
                        initialMessages = before.takeLast(6).dropWhile { !it.fromUser }.map { if (it.fromUser) Message.user(it.text) else Message.model(it.text) },
                        tools = tools.map { tool(Bridge(it.name, it.description, it.parameters)) },
                        extraContext = mapOf("enable_thinking" to false),
                    )).also { talk = it; this@PhoneBrain.about = about }
                }
                read = emptyList()
                val said = StringBuilder()
                // Not the library's own flow: that needs a newer coroutines version than its other parts say, and never ends without it.
                val pieces = Channel<String>(Channel.UNLIMITED)
                c.sendMessageAsync(chat.last().text, object : MessageCallback {
                    override fun onMessage(message: Message) = message.contents.contents.forEach { if (it is Content.Text) pieces.trySend(it.text) }
                    override fun onDone() { pieces.close() }
                    override fun onError(throwable: Throwable) { pieces.close(IllegalStateException(throwable)) }
                })
                try {
                    for (piece in pieces) {
                        said.append(piece)
                        onText(said.toString().trim())
                    }
                } catch (e: CancellationException) {
                    // Half an answer would confuse the next one, so that starts over once the model has really stopped.
                    // After a tool the library starts the model again, so once isn't always enough.
                    work.cancel()
                    withContext(NonCancellable) {
                        withTimeoutOrNull(10_000) {
                            while (!pieces.isClosedForReceive) {
                                c.cancelProcess()
                                while (pieces.tryReceive().isSuccess) Unit
                                delay(50)
                            }
                        }
                    }
                    forget()
                    throw e
                }
                val text = said.toString().trim().ifEmpty { throw AssistantException("The model gave no answer. Try asking in another way.") }
                read = (before.map { it.text } + chat.last().text + text)
                text
            } catch (e: CancellationException) {
                throw e
            } catch (e: AssistantException) {
                forget()
                throw e
            } catch (e: Throwable) {
                // Also when the library doesn't fit this phone, which is an Error in Java.
                forget()
                throw AssistantException(if (engine == null) "The model couldn't start. Close other apps and try again." else "The model got stuck. Try again, or start a new chat.")
            }
        }
    }

    private fun start() = Engine(EngineConfig(model.path, Backend.CPU(), maxNumTokens = TOKENS, cacheDir = cache.apply { mkdirs() }.path)).also {
        try { it.initialize() } catch (e: Throwable) { runCatching { it.close() }; throw e }
    }

    private fun forget() { talk?.let { runCatching { it.close() } }; talk = null; read = emptyList() }

    /** Frees the memory, which is a lot. Waits for an answer that is still being stopped. */
    override fun close() { runBlocking { lock.withLock { forget(); engine?.let { runCatching { it.close() } }; engine = null } } }

    private inner class Bridge(val name: String, val description: String, val parameters: JSONObject) : OpenApiTool {
        override fun getToolDescriptionJsonString() = JSONObject().put("name", name).put("description", description).put("parameters", parameters).toString()
        override fun execute(paramsJsonString: String): String = try {
            if (++calls > MAX_ROUNDS) JSONObject().put("error", "That's enough looking up. Answer now.").toString()
            else runBlocking(work) { tools.first { it.name == name }.run(JSONObject(paramsJsonString)).toString() }
        } catch (e: CancellationException) {
            JSONObject().put("error", "Stopped.").toString()
        } catch (e: Exception) {
            JSONObject().put("error", "That didn't work: check the parameters.").toString()
        }
    }

    companion object {
        private const val TOKENS = 6144
        /** Above this a new conversation starts with only the latest messages, so there's always space for an answer. */
        private const val ROOM = 3584
    }
}
