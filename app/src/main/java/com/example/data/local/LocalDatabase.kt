package com.example.data.local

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
import com.example.data.model.ClipboardSnippet
import com.example.data.model.DocumentCategory
import com.example.data.model.NotebookDocument
import com.example.data.model.NotebookPage
import com.example.data.model.PaperTemplate
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

@Entity(tableName = "notebooks")
data class NotebookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val updatedAtMs: Long,
    val createdAtMs: Long,
    val isCloudSynced: Boolean,
    val isShared: Boolean,
    val shareCode: String?,
    val payloadJson: String
)

@Entity(tableName = "clipboard_clips")
data class ClipboardClipEntity(
    @PrimaryKey val id: String,
    val text: String,
    val imageUri: String?,
    val createdAtMs: Long,
    val isPinned: Boolean = false
)

@Dao
interface NotebookDao {
    @Query("SELECT * FROM notebooks ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<NotebookEntity>>

    @Query("SELECT * FROM notebooks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): NotebookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NotebookEntity)

    @Query("DELETE FROM notebooks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM notebooks")
    suspend fun count(): Int
}

@Dao
interface ClipboardDao {
    @Query("SELECT * FROM clipboard_clips ORDER BY isPinned DESC, createdAtMs DESC LIMIT 30")
    fun observeClips(): Flow<List<ClipboardClipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClip(clip: ClipboardClipEntity)

    @Query("UPDATE clipboard_clips SET isPinned = NOT isPinned WHERE id = :id")
    suspend fun togglePinned(id: String)

    @Query("DELETE FROM clipboard_clips WHERE id = :id")
    suspend fun deleteClip(id: String)

    @Query("DELETE FROM clipboard_clips")
    suspend fun clearAll()
}

@Database(
    entities = [NotebookEntity::class, ClipboardClipEntity::class],
    version = 2,
    exportSchema = false
)
abstract class StyleXDatabase : RoomDatabase() {
    abstract fun notebookDao(): NotebookDao
    abstract fun clipboardDao(): ClipboardDao

    companion object {
        @Volatile
        private var INSTANCE: StyleXDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE clipboard_clips ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): StyleXDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StyleXDatabase::class.java,
                    "stylex_workspace.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
        }
    }
}

class LocalWorkspaceRepository(
    private val notebookDao: NotebookDao,
    private val clipboardDao: ClipboardDao
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val docAdapter = moshi.adapter(NotebookDocument::class.java)

    val notebooks: Flow<List<NotebookDocument>> = notebookDao.observeAll().map { entities ->
        entities.mapNotNull { entity ->
            runCatching { docAdapter.fromJson(entity.payloadJson) }.getOrNull()
        }
    }

    val clipboardClips: Flow<List<ClipboardClipEntity>> = clipboardDao.observeClips()

    val clipboardSnippets: Flow<List<ClipboardSnippet>> = clipboardClips.map { list ->
        list.map {
            ClipboardSnippet(
                id = it.id,
                text = it.text,
                imageUri = it.imageUri,
                isPinned = it.isPinned,
                createdAtMs = it.createdAtMs
            )
        }
    }

    suspend fun ensureSeededIfEmpty() = withContext(Dispatchers.IO) {
        if (notebookDao.count() == 0) {
            val now = System.currentTimeMillis()
            val samples = listOf(
                NotebookDocument(
                    id = "nb_dna_repair",
                    title = "DNA Damage and Repair",
                    updatedAtMs = now,
                    createdAtMs = now - 86_400_000L,
                    subjectTag = "BIOLOGY",
                    isFavourite = true,
                    folderId = "fld_bio",
                    pages = listOf(
                        NotebookPage(id = "page_dna_1", index = 0, template = PaperTemplate.RULED),
                        NotebookPage(id = "page_dna_2", index = 1, template = PaperTemplate.DOTTED),
                        NotebookPage(id = "page_dna_3", index = 2, template = PaperTemplate.GRID),
                        NotebookPage(id = "page_dna_4", index = 3, template = PaperTemplate.BLANK)
                    )
                ),
                NotebookDocument(
                    id = "nb_thermodynamics",
                    title = "Laws of Thermodynamics",
                    updatedAtMs = now - 10_800_000L,
                    createdAtMs = now - 172_800_000L,
                    subjectTag = "PHYSICS",
                    isFavourite = true,
                    folderId = "fld_phys",
                    pages = listOf(
                        NotebookPage(id = "page_th_1", index = 0, template = PaperTemplate.GRAPH),
                        NotebookPage(id = "page_th_2", index = 1, template = PaperTemplate.MATH),
                        NotebookPage(id = "page_th_3", index = 2, template = PaperTemplate.GRID)
                    )
                ),
                NotebookDocument(
                    id = "nb_chemical_bonding",
                    title = "Chemical Bonding & Hybridization",
                    updatedAtMs = now - 86_400_000L,
                    createdAtMs = now - 259_200_000L,
                    subjectTag = "CHEMISTRY",
                    isFavourite = false,
                    folderId = "fld_chem",
                    pages = listOf(
                        NotebookPage(id = "page_ch_1", index = 0, template = PaperTemplate.DOTTED),
                        NotebookPage(id = "page_ch_2", index = 1, template = PaperTemplate.RULED)
                    )
                )
            )
            samples.forEach { saveNotebook(it) }
        }
    }

    suspend fun getNotebook(id: String): NotebookDocument? = withContext(Dispatchers.IO) {
        notebookDao.getById(id)?.let { entity ->
            runCatching { docAdapter.fromJson(entity.payloadJson) }.getOrNull()
        }
    }

    suspend fun createNotebook(
        title: String,
        template: PaperTemplate,
        isInfiniteCanvas: Boolean = false,
        subjectTag: String = "NOTES",
        folderId: String? = null,
        category: DocumentCategory = DocumentCategory.NOTE,
        sizePreset: com.example.data.model.PageSizePreset = com.example.data.model.PageSizePreset.A4,
        isLandscape: Boolean = false,
        backgroundColorArgb: Long = 0xFFFFFFFFL,
        templateDensity: Int = 5,
        templateLineWidth: Float = com.example.data.model.templateLineWidthFromLevel(5),
        customBackgroundImagePath: String? = null,
        customSourcePdfPath: String? = null,
        customPdfPageIndex: Int = -1,
        aspectRatioOverride: Float? = null
    ): NotebookDocument {
        val now = System.currentTimeMillis()
        val id = "nb_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val resolvedDensity = templateDensity.coerceIn(1, 10)
        val resolvedLineW = templateLineWidth.coerceIn(0.4f, 3.0f)
        val effectiveRatio = aspectRatioOverride ?: sizePreset.effectiveAspectRatio(isLandscape)

        fun buildInitialPage(idx: Int) = NotebookPage(
            id = "pg_${UUID.randomUUID().toString().replace("-", "").take(8)}",
            index = idx,
            template = template,
            backgroundImagePath = customBackgroundImagePath,
            sourcePdfPath = customSourcePdfPath,
            pdfPageIndex = customPdfPageIndex,
            backgroundColorArgb = backgroundColorArgb,
            sizePreset = sizePreset,
            isLandscape = isLandscape,
            aspectRatioOverride = aspectRatioOverride,
            templateDensity = resolvedDensity,
            templateLineWidth = resolvedLineW
        )

        val initialPages = if (isInfiniteCanvas) {
            listOf(buildInitialPage(0))
        } else {
            listOf(buildInitialPage(0), buildInitialPage(1))
        }
        val doc = NotebookDocument(
            id = id,
            title = title.ifBlank { if (isInfiniteCanvas) "Infinite Study Canvas" else "Untitled Notebook" },
            updatedAtMs = now,
            createdAtMs = now,
            lastOpenedAtMs = now,
            subjectTag = subjectTag,
            folderId = folderId,
            isInfiniteCanvas = isInfiniteCanvas,
            category = category,
            pageAspectRatio = effectiveRatio,
            pages = initialPages
        )
        saveNotebook(doc)
        return doc
    }

    suspend fun saveNotebook(doc: NotebookDocument) = withContext(Dispatchers.IO) {
        val json = docAdapter.toJson(doc)
        notebookDao.upsert(
            NotebookEntity(
                id = doc.id,
                title = doc.title,
                updatedAtMs = doc.updatedAtMs,
                createdAtMs = doc.createdAtMs,
                isCloudSynced = doc.isCloudSynced,
                isShared = doc.isShared,
                shareCode = doc.shareCode,
                payloadJson = json
            )
        )
    }

    suspend fun deleteNotebook(id: String) = withContext(Dispatchers.IO) {
        notebookDao.deleteById(id)
    }

    fun serializeDocument(doc: NotebookDocument): String = docAdapter.toJson(doc)

    fun deserializeDocument(json: String): NotebookDocument? =
        runCatching { docAdapter.fromJson(json) }.getOrNull()

    suspend fun addClip(text: String, imageUri: String? = null, isPinned: Boolean = false) = withContext(Dispatchers.IO) {
        clipboardDao.insertClip(
            ClipboardClipEntity(
                id = "clip_${UUID.randomUUID().toString().take(8)}",
                text = text,
                imageUri = imageUri,
                createdAtMs = System.currentTimeMillis(),
                isPinned = isPinned
            )
        )
    }

    suspend fun toggleClipPinned(id: String) = withContext(Dispatchers.IO) {
        clipboardDao.togglePinned(id)
    }

    suspend fun deleteClip(id: String) = withContext(Dispatchers.IO) {
        clipboardDao.deleteClip(id)
    }

    suspend fun clearClips() = withContext(Dispatchers.IO) {
        clipboardDao.clearAll()
    }
}
