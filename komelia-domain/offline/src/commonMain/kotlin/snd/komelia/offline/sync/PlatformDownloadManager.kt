package snd.komelia.offline.sync

/**
 * Runs [BookDownloadRunner] in a long-running job (e.g. using system specific APIs)
 * Optionally manages the display of system notifications
 */
interface PlatformDownloadManager {
    /**
     * must return without waiting for downloads
     * @param restart replace a job that is already scheduled, e.g. the one waiting for the next attempt
     */
    fun startDownloads(restart: Boolean)
}
