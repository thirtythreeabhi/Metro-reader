package com.metroreader.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

enum class RootSourceType(val displayName: String) {
    FOLDER("Folder"),
    ZIP("ZIP Archive"),
    TAR_GZ("tar.gz Archive"),
    SINGLE_FILE("Single File")
}

@Entity(tableName = "project_roots")
data class ProjectRootEntity(
    @PrimaryKey val rootId: String,
    val displayName: String,
    val sourceType: String,
    val uriString: String,
    val sizeBytes: Long?,
    val lastReadPath: String?,
    val lastOpenedEpochMs: Long,
    val isUnavailable: Boolean = false,
    val downloadUrl: String? = null,
    val remoteFingerprint: String? = null
)

@Entity(tableName = "reading_positions", primaryKeys = ["rootId", "relativePath"])
data class ReadingPositionEntity(
    val rootId: String,
    val relativePath: String,
    val firstVisibleLine: Int,
    val firstVisibleOffsetPx: Int,
    val foldedLinesCsv: String,
    val updatedEpochMs: Long,
    val mdFirstVisibleBlock: Int = 0,
    val mdFirstVisibleOffsetPx: Int = 0
)

@Entity(tableName = "read_files", primaryKeys = ["rootId", "relativePath"])
data class ReadFileEntity(
    val rootId: String,
    val relativePath: String,
    val markedEpochMs: Long
)

data class RootReadCount(val rootId: String, val count: Int)

@Entity(tableName = "recent_files", primaryKeys = ["rootId", "relativePath"])
data class RecentFileEntity(
    val rootId: String,
    val relativePath: String,
    val fileName: String,
    val openedEpochMs: Long
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rootId: String,
    val relativePath: String,
    val lineNumber: Int,
    val label: String,
    val snippet: String,
    val createdEpochMs: Long
)

enum class BookmarkLabel(val text: String) {
    TODO("TODO"),
    INTERESTING("Interesting"),
    QUESTION("Question"),
    REVISIT("Revisit")
}

@Dao
interface ProjectRootDao {
    @Query("SELECT * FROM project_roots ORDER BY lastOpenedEpochMs DESC")
    fun observeAll(): Flow<List<ProjectRootEntity>>

    @Query("SELECT * FROM project_roots ORDER BY lastOpenedEpochMs DESC LIMIT 1")
    suspend fun getMostRecent(): ProjectRootEntity?

    @Query("SELECT * FROM project_roots WHERE rootId = :rootId")
    suspend fun getById(rootId: String): ProjectRootEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(root: ProjectRootEntity)

    @Query("UPDATE project_roots SET lastReadPath = :path, lastOpenedEpochMs = :timeMs, isUnavailable = 0 WHERE rootId = :rootId")
    suspend fun updateLastRead(rootId: String, path: String, timeMs: Long)

    @Query("UPDATE project_roots SET isUnavailable = :unavailable WHERE rootId = :rootId")
    suspend fun setUnavailable(rootId: String, unavailable: Boolean)

    @Query("UPDATE project_roots SET remoteFingerprint = :fingerprint WHERE rootId = :rootId")
    suspend fun updateRemoteFingerprint(rootId: String, fingerprint: String)

    @Query("DELETE FROM project_roots WHERE rootId = :rootId")
    suspend fun deleteById(rootId: String)
}

@Dao
interface ReadingPositionDao {
    @Query("SELECT * FROM reading_positions WHERE rootId = :rootId AND relativePath = :path")
    suspend fun get(rootId: String, path: String): ReadingPositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReadingPositionEntity)

    @Query("DELETE FROM reading_positions WHERE rootId = :rootId")
    suspend fun deleteForRoot(rootId: String)
}

@Dao
interface ReadFileDao {
    @Query("SELECT relativePath FROM read_files WHERE rootId = :rootId")
    fun observePaths(rootId: String): Flow<List<String>>

    @Query("SELECT relativePath FROM read_files WHERE rootId = :rootId")
    suspend fun getPaths(rootId: String): List<String>

    @Query("SELECT rootId, COUNT(*) AS count FROM read_files GROUP BY rootId")
    fun observeCounts(): Flow<List<RootReadCount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<ReadFileEntity>)

    @Query("DELETE FROM read_files WHERE rootId = :rootId AND relativePath IN (:paths)")
    suspend fun deletePaths(rootId: String, paths: List<String>)

    @Query("DELETE FROM read_files WHERE rootId = :rootId")
    suspend fun deleteForRoot(rootId: String)
}

@Dao
interface RecentFileDao {
    @Query("SELECT * FROM recent_files WHERE rootId = :rootId ORDER BY openedEpochMs DESC LIMIT 20")
    fun observeForRoot(rootId: String): Flow<List<RecentFileEntity>>

    @Query("SELECT * FROM recent_files WHERE rootId = :rootId ORDER BY openedEpochMs DESC LIMIT 20")
    suspend fun getForRoot(rootId: String): List<RecentFileEntity>

    @Query("SELECT * FROM recent_files ORDER BY openedEpochMs DESC LIMIT 50")
    fun observeAll(): Flow<List<RecentFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentFileEntity)

    @Query("DELETE FROM recent_files WHERE rootId = :rootId AND relativePath NOT IN (SELECT relativePath FROM recent_files WHERE rootId = :rootId ORDER BY openedEpochMs DESC LIMIT 20)")
    suspend fun trimRoot(rootId: String)

    @Query("DELETE FROM recent_files WHERE (rootId || ':' || relativePath) NOT IN (SELECT (rootId || ':' || relativePath) FROM recent_files ORDER BY openedEpochMs DESC LIMIT 50)")
    suspend fun trimGlobal()

    @Query("DELETE FROM recent_files WHERE rootId = :rootId")
    suspend fun deleteForRoot(rootId: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE rootId = :rootId ORDER BY relativePath, lineNumber")
    fun observeForRoot(rootId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE rootId = :rootId AND relativePath = :path ORDER BY lineNumber")
    fun observeForFile(rootId: String, path: String): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE rootId = :rootId")
    suspend fun deleteForRoot(rootId: String)
}

@Entity(tableName = "archive_indices")
data class ArchiveIndexEntity(
    @PrimaryKey val rootId: String,
    val collapsedRootName: String?,
    val entriesJson: String,
    val updatedEpochMs: Long
)

@Dao
interface ArchiveIndexDao {
    @Query("SELECT * FROM archive_indices WHERE rootId = :rootId")
    suspend fun get(rootId: String): ArchiveIndexEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ArchiveIndexEntity)

    @Query("DELETE FROM archive_indices WHERE rootId = :rootId")
    suspend fun deleteForRoot(rootId: String)
}

@Database(
    entities = [
        ProjectRootEntity::class,
        ReadingPositionEntity::class,
        RecentFileEntity::class,
        ReadFileEntity::class,
        BookmarkEntity::class,
        ArchiveIndexEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class MetroDatabase : RoomDatabase() {
    abstract fun projectRootDao(): ProjectRootDao
    abstract fun readingPositionDao(): ReadingPositionDao
    abstract fun recentFileDao(): RecentFileDao
    abstract fun readFileDao(): ReadFileDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun archiveIndexDao(): ArchiveIndexDao

    companion object {
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `read_files` (`rootId` TEXT NOT NULL, `relativePath` TEXT NOT NULL, " +
                        "`markedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`rootId`, `relativePath`))"
                )
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE project_roots ADD COLUMN remoteFingerprint TEXT")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE project_roots ADD COLUMN downloadUrl TEXT")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reading_positions ADD COLUMN mdFirstVisibleBlock INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE reading_positions ADD COLUMN mdFirstVisibleOffsetPx INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): MetroDatabase =
            Room.databaseBuilder(context.applicationContext, MetroDatabase::class.java, "metro_reader.db")
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .fallbackToDestructiveMigration()
                .build()
    }
}
