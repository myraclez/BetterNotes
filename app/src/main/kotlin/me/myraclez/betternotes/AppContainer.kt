package me.myraclez.betternotes

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.work.Configuration
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.myraclez.betternotes.core.storage.NotebookRepository
import me.myraclez.betternotes.core.storage.NotebookStore
import me.myraclez.betternotes.core.storage.RoomLibraryIndex
import me.myraclez.betternotes.core.storage.SettingsRepository
import me.myraclez.betternotes.library.CoverImages
import me.myraclez.betternotes.library.PdfImporter
import me.myraclez.betternotes.pdf.PdfPasswords
import me.myraclez.betternotes.pdf.PdfiumEngine
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Creates the app's single instances. Construction is cheap; nothing touches the disk until the repositories are loaded. */
class AppContainer(context: Context) {
    private val application = context.applicationContext
    private val root = File(context.filesDir, "library")
    /** App-wide background work that must outlive a screen: debounced search indexing (decision 0014). */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // One database for the library rows and the search index (decisions 0011 and 0014).
    private val index = RoomLibraryIndex(context)
    val notebooks = NotebookRepository(
        NotebookStore(root),
        Dispatchers.IO,
        index = index,
        search = index,
        background = background,
        onPdfPagesAdded = { background.launch(Dispatchers.IO) { enqueuePdfText(ExistingWorkPolicy.APPEND_OR_REPLACE) } },
    )
    val settings = SettingsRepository(root, Dispatchers.IO)
    val licenseDispatcher = Dispatchers.IO

    /** PDFium loads when the first PDF is opened, not here (decision 0012). */
    val pdf = PdfiumEngine()
    internal val editorInput = EditorInputIdle(SystemClock::uptimeMillis)
    internal val pdfTextIndexer = PdfTextIndexer(notebooks, pdf::openForText, editorInput::awaitIdle)

    /** Passwords of protected PDFs, in memory for this app session only (decision 0013). */
    val pdfPasswords = PdfPasswords()
    val pdfImporter = PdfImporter(notebooks, pdf, pdfPasswords, Dispatchers.Default)
    val covers = CoverImages(notebooks, Dispatchers.Default)

    private val searchChecked = AtomicBoolean(false)
    private val libraryLoad = Mutex()
    private var libraryChecked = false

    /** A worker can start the process before there is an activity. Share the initial load with it. */
    suspend fun loadLibrary() = libraryLoad.withLock {
        if (!libraryChecked) {
            notebooks.load()
            libraryChecked = true
        }
    }

    /** Once per process, after the library has loaded: repairs page text in the search index in the background. */
    fun checkSearchOnce() {
        if (searchChecked.compareAndSet(false, true)) background.launch(Dispatchers.IO) {
            notebooks.checkSearch()
            if (notebooks.pendingPdfText().isNotEmpty()) enqueuePdfText(ExistingWorkPolicy.KEEP)
        }
    }

    private suspend fun enqueuePdfText(policy: ExistingWorkPolicy) {
        try {
            val work = OneTimeWorkRequestBuilder<PdfTextWorker>().setInitialDelay(1, TimeUnit.SECONDS).build()
            WorkManager.getInstance(application)
                .enqueueUniqueWork("pdf-text-search", policy, work)
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Import is already committed. The next library load checks for work that was not saved.
            Log.w("PdfTextWorker", "Could not queue PDF text indexing", e)
        }
    }
}

class BetterNotesApplication : Application(), Configuration.Provider {
    val container: AppContainer by lazy { AppContainer(this) }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()
}
