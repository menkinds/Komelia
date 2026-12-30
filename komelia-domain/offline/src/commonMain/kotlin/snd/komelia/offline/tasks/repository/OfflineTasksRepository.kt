package snd.komelia.offline.tasks.repository

import snd.komelia.offline.tasks.model.TaskData
import snd.komelia.offline.tasks.model.TaskEntry
import snd.komga.client.book.KomgaBookId

interface OfflineTasksRepository {
    suspend fun takeNew(): TaskEntry?
    suspend fun save(entry: TaskEntry)
    suspend fun save(tasks: Collection<TaskEntry>)
    suspend fun delete(taskId: String)
    suspend fun resetAllRunning(): Int

    /** download queue in the order it was added */
    suspend fun findDownloads(): List<TaskData.DownloadBook>
    suspend fun addDownloads(books: Collection<TaskData.DownloadBook>)
    suspend fun deleteDownloads(bookIds: Collection<KomgaBookId>)
}