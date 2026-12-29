package com.stash.logger.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "notifications", indices = [Index("sbnKey"), Index("postedAt"), Index("pkg")])
data class Notif(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sbnKey: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val text: String,
    val searchText: String,
    val category: String,
    val importance: Int,
    val ongoing: Boolean,
    val hasImage: Boolean,
    val hasActions: Boolean,
    val postedAt: Long,
    val updatedAt: Long,
    val removedAt: Long? = null,
    val removeReason: String? = null,
    val iconPath: String? = null,
    val picturePath: String? = null,
    /** JSON array of {name, rows: [[label, value]]}. */
    val details: String,
    val rawExtras: String,
    /** JSON array of earlier versions: {at, title, text}. */
    val history: String = "[]",
)

@Entity(tableName = "clips", indices = [Index("copiedAt")])
data class Clip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val type: String,
    val mime: String,
    val label: String,
    val html: String?,
    val uri: String?,
    val sensitive: Boolean,
    val sourceApp: String?,
    val method: String,
    val clipStamp: Long,
    val copiedAt: Long,
    val times: Int = 1,
    val pinned: Boolean = false,
    /** Set for copied pictures: our saved copy. [text] then only describes it. */
    val imagePath: String? = null,
)

data class AppRef(val pkg: String, val appName: String)

/** [lines] also counts the earlier messages held inside message notifications. */
data class AppGroup(val pkg: String, val appName: String, val count: Int, val latest: Long, val lines: Int)

/**
 * Apps such as WhatsApp post a "group summary" alongside each message, repeating it. Like the phone's
 * own history, the lists leave a summary out when a real notification from that app came with it.
 * Nothing is deleted: exports still hold both.
 */
private const val NOT_A_COPY = """
        NOT (notifications.details LIKE '%"Flags","%group summary%' AND EXISTS (
            SELECT 1 FROM notifications c
            WHERE c.pkg = notifications.pkg AND c.details NOT LIKE '%"Flags","%group summary%'
              AND (c.postedAt BETWEEN notifications.postedAt - 3000 AND notifications.postedAt + 3000
                -- A chat notification updated since then has moved on from the summary's time.
                -- WhatsApp's chats have no category, so they are known by their messaging layout.
                OR (c.details LIKE '%"Template","MessagingStyle"%' AND c.updatedAt >= notifications.postedAt - 3000))))
"""

/** The notification filters, shared by the flat list and the per-app counts. */
private const val NOTIF_MATCHES = """
        (:q = '' OR searchText LIKE '%' || :q || '%' ESCAPE '\')
        AND (:anyApp OR pkg IN (:apps))
        AND postedAt >= :from AND postedAt <= :to
        AND (:anyCategory OR category IN (:categories))
        AND importance >= :minImportance AND importance <= :maxImportance
        AND (NOT :ongoing OR ongoing) AND (NOT :image OR hasImage)
        AND (NOT :actions OR hasActions) AND (NOT :removed OR removedAt IS NOT NULL)
        AND (NOT :updated OR history != '[]') AND (NOT :removedByApp OR removeReason = 'Removed by the app')
        AND """ + NOT_A_COPY

@Dao
interface NotifDao {
    @Query(
        "SELECT * FROM notifications WHERE " + NOTIF_MATCHES +
            """ ORDER BY
          CASE WHEN :sort = 2 THEN appName END COLLATE NOCASE ASC,
          CASE WHEN :sort = 1 THEN postedAt END ASC,
          postedAt DESC
        LIMIT :limit"""
    )
    fun search(
        q: String, anyApp: Boolean, apps: List<String>, from: Long, to: Long,
        anyCategory: Boolean, categories: List<String>, minImportance: Int, maxImportance: Int,
        ongoing: Boolean, image: Boolean, actions: Boolean, removed: Boolean, updated: Boolean, removedByApp: Boolean,
        sort: Int, limit: Int,
    ): Flow<List<Notif>>

    /** The same matches as [search], counted per app. */
    @Query(
        "SELECT pkg, MAX(appName) AS appName, COUNT(*) AS count, MAX(postedAt) AS latest, " +
            """SUM(1 + CASE WHEN category = 'msg' OR details LIKE '%"Template","MessagingStyle"%' THEN (LENGTH(history) - LENGTH(REPLACE(history, '{"at":', ''))) / 6 ELSE 0 END) AS lines """ +
            "FROM notifications WHERE " +
            NOTIF_MATCHES +
            """ GROUP BY pkg ORDER BY
          CASE WHEN :sort = 2 THEN MAX(appName) END COLLATE NOCASE ASC,
          CASE WHEN :sort = 1 THEN MAX(postedAt) END ASC,
          MAX(postedAt) DESC"""
    )
    fun groups(
        q: String, anyApp: Boolean, apps: List<String>, from: Long, to: Long,
        anyCategory: Boolean, categories: List<String>, minImportance: Int, maxImportance: Int,
        ongoing: Boolean, image: Boolean, actions: Boolean, removed: Boolean, updated: Boolean, removedByApp: Boolean,
        sort: Int,
    ): Flow<List<AppGroup>>

    @Query("SELECT * FROM notifications WHERE id = :id")
    fun watch(id: Long): Flow<Notif?>

    @Query("SELECT * FROM notifications WHERE sbnKey = :key AND removedAt IS NULL ORDER BY id DESC LIMIT 1")
    suspend fun active(key: String): Notif?

    @Query("UPDATE notifications SET removedAt = :at, removeReason = 'While Stash was not running' WHERE removedAt IS NULL AND sbnKey NOT IN (:showing)")
    suspend fun closeMissing(showing: List<String>, at: Long)

    @Query("SELECT pkg, MAX(appName) AS appName FROM notifications GROUP BY pkg ORDER BY appName COLLATE NOCASE")
    fun apps(): Flow<List<AppRef>>

    @Query("SELECT COUNT(*) FROM notifications WHERE postedAt >= :from AND " + NOT_A_COPY)
    fun countSince(from: Long): Flow<Int>

    @Query("SELECT iconPath FROM notifications WHERE iconPath IS NOT NULL UNION SELECT picturePath FROM notifications WHERE picturePath IS NOT NULL")
    suspend fun imagePaths(): List<String>

    @Query("SELECT * FROM notifications WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<Notif>

    /** The hidden summaries of these rows, so that deleting a message does not bring its copy to light. */
    @Query(
        """SELECT * FROM notifications s WHERE s.details LIKE '%"Flags","%group summary%' AND s.id NOT IN (:ids) AND EXISTS (
            SELECT 1 FROM notifications c WHERE c.id IN (:ids) AND c.pkg = s.pkg
              AND c.postedAt BETWEEN s.postedAt - 3000 AND s.postedAt + 3000)"""
    )
    suspend fun copiesOf(ids: List<Long>): List<Notif>

    @Query("SELECT * FROM notifications ORDER BY postedAt DESC")
    suspend fun all(): List<Notif>

    @Query("SELECT * FROM notifications WHERE postedAt BETWEEN :from AND :to ORDER BY postedAt DESC")
    suspend fun between(from: Long, to: Long): List<Notif>

    @Query("SELECT COUNT(*) FROM notifications WHERE postedAt BETWEEN :from AND :to")
    suspend fun countBetween(from: Long, to: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rows: List<Notif>)

    @Update
    suspend fun update(row: Notif)

    @Query("DELETE FROM notifications WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("DELETE FROM notifications WHERE postedAt < :before")
    suspend fun deleteOlderThan(before: Long)

    @Query("DELETE FROM notifications")
    suspend fun clear()
}

@Dao
interface ClipDao {
    @Query(
        """SELECT * FROM clips WHERE
        (:q = '' OR text LIKE '%' || :q || '%' ESCAPE '\')
        AND (:type = '' OR type = :type)
        AND (:anyApp OR IFNULL(sourceApp, '') IN (:apps))
        AND (NOT :pinnedOnly OR pinned)
        AND (NOT :sensitiveOnly OR sensitive)
        AND copiedAt >= :from AND copiedAt <= :to
        ORDER BY CASE WHEN :oldest THEN copiedAt END ASC, copiedAt DESC
        LIMIT :limit"""
    )
    fun search(
        q: String, type: String, anyApp: Boolean, apps: List<String>, pinnedOnly: Boolean, sensitiveOnly: Boolean,
        from: Long, to: Long, oldest: Boolean, limit: Int,
    ): Flow<List<Clip>>

    /** Items saved while there was still a "Code" type. */
    @Query("UPDATE clips SET type = 'Text' WHERE type = 'Code'")
    suspend fun retypeCode()

    /** Source apps of saved clips; "" stands for items whose app is not known. */
    @Query("SELECT DISTINCT IFNULL(sourceApp, '') FROM clips")
    fun apps(): Flow<List<String>>

    @Query("SELECT * FROM clips WHERE id = :id")
    fun watch(id: Long): Flow<Clip?>

    @Query("SELECT COUNT(*) FROM clips WHERE copiedAt >= :from")
    fun countSince(from: Long): Flow<Int>

    @Query("SELECT * FROM clips WHERE text = :text AND imagePath IS NULL ORDER BY copiedAt DESC LIMIT 1")
    suspend fun byText(text: String): Clip?

    @Query("SELECT * FROM clips WHERE imagePath = :path LIMIT 1")
    suspend fun byImage(path: String): Clip?

    @Query("SELECT imagePath FROM clips WHERE imagePath IS NOT NULL")
    suspend fun imagePaths(): List<String>

    @Query("SELECT * FROM clips WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<Clip>

    @Query("SELECT * FROM clips ORDER BY copiedAt DESC")
    suspend fun all(): List<Clip>

    @Query("SELECT * FROM clips WHERE copiedAt BETWEEN :from AND :to ORDER BY copiedAt DESC")
    suspend fun between(from: Long, to: Long): List<Clip>

    @Query("SELECT COUNT(*) FROM clips WHERE copiedAt BETWEEN :from AND :to")
    suspend fun countBetween(from: Long, to: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rows: List<Clip>)

    @Update
    suspend fun update(row: Clip)

    @Query("DELETE FROM clips WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("DELETE FROM clips WHERE copiedAt < :before AND NOT pinned")
    suspend fun deleteOlderThan(before: Long)

    @Query("DELETE FROM clips")
    suspend fun clear()
}

@Database(entities = [Notif::class, Clip::class], version = 2, exportSchema = false)
abstract class StashDb : RoomDatabase() {
    abstract fun notifications(): NotifDao
    abstract fun clips(): ClipDao

    companion object {
        private val ADD_CLIP_IMAGES = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE clips ADD COLUMN imagePath TEXT")
            }
        }

        fun create(context: Context): StashDb =
            Room.databaseBuilder(context, StashDb::class.java, "stash.db").addMigrations(ADD_CLIP_IMAGES).build()
    }
}
