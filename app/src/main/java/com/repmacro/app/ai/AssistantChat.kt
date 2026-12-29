package com.repmacro.app.ai

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.repmacro.app.data.ExerciseLibrary
import com.repmacro.app.data.FoodInfo
import com.repmacro.app.data.Helper
import com.repmacro.app.data.Repo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** One conversation. It is only kept in memory and gone when the app closes. */
class AssistantChat(private val context: Context, private val scope: CoroutineScope, private val repo: Repo, library: ExerciseLibrary, private val vault: KeyVault, val models: Models) {
    /** Makes the model to talk to; replaced in tests. */
    var brainFor: (Helper) -> Brain? = ::make
    /** Reads online; replaced in tests. */
    var articles: suspend (String) -> List<Article> = Wikipedia()::find
    var products: suspend (String) -> List<FoodInfo> = repo::searchOnline
    private val assistant = Assistant(repo, library)
    private var brain: Pair<Helper, Brain>? = null
    private var job: Job? = null

    val turns = mutableStateListOf<Turn>()
    /** The answer so far while the model is busy, null when it isn't. */
    var writing by mutableStateOf<String?>(null)
        private set
    /** What the model wants to look up, while it waits for a yes or no. */
    var asking by mutableStateOf<Asking?>(null)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    var hasKey by mutableStateOf(vault.present)
        private set
    var checkingKey by mutableStateOf(false)
        private set
    var keyProblem by mutableStateOf<String?>(null)
        private set

    fun ready(h: Helper?) = when (h) { null -> false; Helper.GEMINI -> hasKey; else -> h.model in models.state.value.ready }

    fun ask(text: String) {
        val q = text.trim().take(4000)
        if (q.isEmpty() || writing != null) return
        turns.add(Turn(true, q))
        reply()
    }
    fun again() { if (writing == null && turns.lastOrNull()?.fromUser == true) reply() }

    private fun reply() {
        problem = null
        writing = ""
        job = scope.launch {
            val cards = mutableListOf<Proposal>()
            var text = ""
            val pages = mutableListOf<Page>()
            val research = Research(::permission, { synchronized(pages) { if (it !in pages) pages += it } }, { articles(it) }, { products(it) })
            try {
                val prefs = repo.settings.prefs.value
                val helper = prefs.helper
                val b = brain?.takeIf { it.first == helper }?.second ?: run {
                    closeBrain()
                    helper?.let { h -> brainFor(h)?.also { brain = h to it } } ?: throw AssistantException("Choose a model first.")
                }
                val onPhone = helper != Helper.GEMINI
                val about = assistant.about(onPhone || prefs.shareWithGemini, short = onPhone, canLookUp = onPhone)
                text = b.answer(about, turns.toList(), assistant.tools(research.takeIf { onPhone }) { synchronized(cards) { cards.removeAll { c -> c::class == it::class }; cards += it } }) { scope.launch(Dispatchers.Main.immediate) { if (writing != null) writing = it } }
                turns.add(Turn(false, text, cards.toList(), pages = pages.toList()))
            } catch (e: CancellationException) {
                // Whatever was written before Stop stays.
                writing?.takeIf { it.isNotBlank() }?.let { turns.add(Turn(false, it, cards.toList(), pages = pages.toList())) }
                throw e
            } catch (e: AssistantException) {
                problem = e.message
            } catch (e: Exception) {
                problem = "That didn't work. Try again."
            } finally {
                writing = null
            }
        }
    }
    fun stop() { job?.cancel() }

    private suspend fun permission(place: Place, words: String): Boolean {
        val q = Asking(place, words)
        asking = q
        return try { q.answer.await() } finally { asking = null }
    }
    fun allow(yes: Boolean) { asking?.answer?.complete(yes) }

    fun clear() { stop(); turns.clear(); problem = null; assistant.forget() }

    /** The model on the phone takes a lot of memory, so it only stays while the chat is open. */
    fun leave() { stop(); closeBrain() }
    private fun closeBrain() { brain?.second?.let { old -> scope.launch(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { old.close() } }; brain = null }

    /** Saves what a card offers, once. The card says so itself: a message at the bottom would cover the text field. */
    suspend fun take(turn: Int, card: Int) {
        val t = turns.getOrNull(turn) ?: return
        if (card in t.done) return
        turns[turn] = t.copy(done = t.done + card)
        when (val p = t.proposals[card]) {
            is Proposal.Plan -> repo.addRoutine(p.name, p.exercises.map { Triple(it.exercise, it.sets, it.warmUps) })
            is Proposal.Food -> p.items.forEach { repo.log(repo.asFood(it.food), it.amount, it.unit, p.meal, LocalDate.now()) }
        }
    }

    // --- choosing a model ---
    fun saveKey(typed: String, onDone: () -> Unit) {
        val key = typed.trim()
        if (key.isEmpty() || checkingKey) return
        keyProblem = null
        // Anything else can't be sent in a header, so it isn't a key.
        if (key.any { it.code !in 33..126 }) { keyProblem = "That doesn't look like a key. Copy it again from Google AI Studio."; return }
        checkingKey = true
        scope.launch {
            try {
                Gemini(key).check()
                withContext(Dispatchers.IO) { vault.save(key) }
                hasKey = true
                closeBrain()
                onDone()
            } catch (e: AssistantException) {
                keyProblem = e.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                keyProblem = "This phone couldn't store the key."
            } finally {
                checkingKey = false
            }
        }
    }
    fun removeKey() { vault.remove(); hasKey = false; leave() }
    fun removeModel(m: PhoneModel) { leave(); models.remove(m) }
    /** Keeps an eye on a download. The first model to arrive is used right away. */
    fun follow() {
        scope.launch {
            models.watch()
            if (!ready(repo.settings.prefs.value.helper)) models.state.value.ready.firstOrNull()?.let { m -> repo.settings.update { p -> p.copy(helper = Helper.entries.first { it.model == m }) } }
        }
    }

    private fun make(h: Helper): Brain? = when (h) {
        Helper.GEMINI -> vault.read()?.let(::Gemini)
        else -> h.model?.takeIf { it in models.state.value.ready }?.let { m -> PhoneBrain(models.file(m)!!, File(context.cacheDir, "model")) }
    }
}
