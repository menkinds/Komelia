package snd.komelia.db.offline.tables

import org.jetbrains.exposed.v1.core.Table

/**
 * Libraries the server shares with the user (all of them, also the ones without downloads).
 * No foreign key to LIBRARY since V2: only downloaded libraries have a LIBRARY row.
 */
object OfflineUserLibrarySharingTable : Table("USER_LIBRARY_SHARING") {
    val userId = text("user_id")
    val libraryId = text("library_id")

    override val primaryKey = PrimaryKey(userId, libraryId)

    init {
        foreignKey(userId, target = OfflineUserTable.primaryKey)
    }
}
