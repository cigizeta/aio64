package io.github.cigizeta.aio64.wikibook

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * The files in [dir]: index.json, the list, and html/<id>.json for every page read.
 * Nothing is ever deleted: the whole book is about 4 MB. [limit] is only a
 * safeguard: above it, new pages are not stored. A file that cannot be read
 * counts as absent, and one that cannot be written is done without.
 */
class WikiStore(private val dir: File, private val limit: Long = 8L * 1024 * 1024) {
    private val listFile = File(dir, "index.json")
    private val pages = File(dir, "html")

    fun list(): WikiList? = read(listFile, WikiList.serializer())

    fun save(list: WikiList) = write(listFile, Json.encodeToString(WikiList.serializer(), list))

    fun page(id: Long): WikiPage? = read(pageFile(id), WikiPage.serializer())

    fun save(page: WikiPage) {
        val file = pageFile(page.id)
        val text = Json.encodeToString(WikiPage.serializer(), page)
        val others = listFile.length() + pages.listFiles().orEmpty().filter { it != file }.sumOf { it.length() }
        if (others + text.encodeToByteArray().size <= limit) write(file, text)
    }

    private fun pageFile(id: Long) = File(pages, "$id.json")

    private fun <T> read(file: File, serializer: KSerializer<T>): T? = try {
        if (file.isFile) Json.decodeFromString(serializer, file.readText()) else null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IOException) {
        null
    }

    private fun write(file: File, text: String) {
        try {
            file.parentFile?.mkdirs()
            val temporary = File(file.path + ".tmp")
            temporary.writeText(text)
            Files.move(temporary.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } catch (_: IOException) {
            // Shown all the same; asked for again another time.
        }
    }
}

/**
 * The Wikibook from [api], kept in [store]. One request at a time, as
 * Wikimedia asks. A request under way when its reader is cancelled still ends
 * and is stored; those waiting for their turn are dropped.
 */
class StoredWikibook(
    private val store: WikiStore,
    private val api: WikibooksApi = WikibooksApi(),
    private val now: () -> Long = System::currentTimeMillis,
) : Wikibook {
    private val oneAtATime = Mutex()

    @Volatile private var list: WikiList? = null

    override suspend fun list(): WikiList? = list ?: withContext(Dispatchers.IO) { store.list() }?.also { list = it }

    /** A clock set back counts as old too. */
    override fun isOld(list: WikiList): Boolean = now() - list.fetched !in 0..WEEK

    override suspend fun freshList(): WikiList = oneAtATime.withLock {
        // Perhaps fetched while waiting for this turn.
        list()?.takeUnless(::isOld)?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            val listed = api.list()
            val titles = WikiTitles()
            val entries = listed.mapNotNull { page ->
                titles.read(page.title)?.let { WikiEntry(page.id, page.title, page.revision, page.length, it.moves, it.key) }
            }
            WikiList(now(), entries).also {
                store.save(it)
                list = it
            }
        }
    }

    override suspend fun stored(entry: WikiEntry): WikiPage? = withContext(Dispatchers.IO) { store.page(entry.id) }

    override suspend fun page(entry: WikiEntry): WikiPage? = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            store.page(entry.id)?.takeIf { it.revision >= entry.revision } ?: api.page(entry.id)?.also(store::save)
        }
    }

    override suspend fun read(page: WikiPage): List<WikiBlock> = withContext(Dispatchers.Default) { readWikiHtml(page.html) }

    private companion object {
        const val WEEK = 7L * 24 * 60 * 60 * 1000
    }
}
