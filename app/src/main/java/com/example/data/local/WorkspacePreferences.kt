package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.data.model.AppThemeMode
import com.example.data.model.CustomTemplateEntry
import com.example.data.model.EraserMode
import com.example.data.model.GestureAction
import com.example.data.model.InputMode
import com.example.data.model.NotebookFolder
import com.example.data.model.PageSizePreset
import com.example.data.model.PaperTemplate
import com.example.data.model.PenInstrumentConfig
import com.example.data.model.PenVariant
import com.example.data.model.SavedShapePreset
import com.example.data.model.StylusButtonAction
import com.example.data.model.TapeDrawMode
import com.example.data.model.TapePattern
import com.example.data.model.templateLineWidthFromLevel
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private val workspaceDataStoreRegistry = ConcurrentHashMap<String, DataStore<Preferences>>()

private val Context.workspaceDataStore: DataStore<Preferences>
    get() {
        val appCtx = applicationContext ?: this
        val dirKey = appCtx.filesDir.absolutePath
        return workspaceDataStoreRegistry.getOrPut(dirKey) {
            PreferenceDataStoreFactory.create(
                produceFile = { appCtx.preferencesDataStoreFile("stylex_prefs") }
            )
        }
    }

data class WorkspaceSettingsState(
    val defaultInputMode: InputMode = InputMode.FINGER,
    val defaultTemplate: PaperTemplate = PaperTemplate.BLANK,
    val defaultPageSize: PageSizePreset = PageSizePreset.A4,
    val defaultPageIsLandscape: Boolean = false,
    val defaultPaperColorArgb: Long = 0xFFFFFFFFL,
    val defaultTemplateDensity: Int = 5,
    val defaultTemplateLineWidth: Float = templateLineWidthFromLevel(5),
    val defaultCustomTemplatePath: String? = null,
    val customTemplates: List<CustomTemplateEntry> = emptyList(),
    val themeMode: AppThemeMode = AppThemeMode.NAVY_VIOLET,
    val autoHideToolbarOnWrite: Boolean = false,
    val pressureSensitivityEnabled: Boolean = true,
    val palmRejectionEnabled: Boolean = true,
    val twoFingerTapAction: GestureAction = GestureAction.UNDO,
    val threeFingerTapAction: GestureAction = GestureAction.REDO,
    val singleFingerDoubleTapAction: GestureAction = GestureAction.ZOOM_RESET,
    val stylusDoubleClickAction: StylusButtonAction = StylusButtonAction.SWITCH_ERASER,
    val stylusHoldAction: StylusButtonAction = StylusButtonAction.SWITCH_LASSO,
    val stylusPrimaryClickAction: StylusButtonAction = StylusButtonAction.LAST_TOOL,
    val stylusSqueezeAction: StylusButtonAction = StylusButtonAction.SWITCH_COLOR,
    val customThicknesses: List<Float> = listOf(3f, 7f, 14f),
    val favouriteColors: List<Long> = listOf(0xFF111827L, 0xFF7C3AEDL, 0xFF2563EBL, 0xFFEC4899L),
    val recentColors: List<Long> = listOf(0xFF111827L, 0xFFEC4899L, 0xFF2563EBL, 0xFF10B981L, 0xFFF59E0BL),
    val aiExternalDataConsentGranted: Boolean = false,
    val clipboardPrivacyConfirm: Boolean = true,
    val rewardedPassExpiresAtMs: Long = 0L,
    val penConfigs: Map<PenVariant, PenInstrumentConfig> = PenVariant.entries.associateWith {
        PenInstrumentConfig.defaultFor(it)
    },
    val favouriteCollectionIds: Set<String> = setOf("dreamy_skies", "study_pro"),
    val activeToolbarColors: List<Long> = listOf(0xFF111827L, 0xFFEC4899L, 0xFF2563EBL, 0xFF10B981L, 0xFFF59E0BL),
    val activeColourCollectionId: String? = null,
    val marketplaceToolExpiries: Map<String, Long> = emptyMap(),
    val marketplaceUnlockedTemplates: Set<String> = emptySet(),
    val savedShapePresets: List<SavedShapePreset> = emptyList(),
    val eraserMode: EraserMode = EraserMode.STROKE,
    val eraserSize: Float = 28f,
    val eraseLockedObjects: Boolean = false,
    val eraseInkStrokes: Boolean = true,
    val eraseHighlighterOnly: Boolean = false,
    val eraseShapes: Boolean = true,
    val autoSwitchBackToPreviousTool: Boolean = false,
    val eraserPresetSizes: List<Float> = listOf(14f, 28f, 48f),
    val tapeDrawMode: TapeDrawMode = TapeDrawMode.FREE_STRIP,
    val tapePattern: TapePattern = TapePattern.SOLID,
    val tapeThickness: Float = 34f,
    val tapeColorArgb: Long = 0xFF38BDF8L
)

class WorkspacePreferences(private val context: Context) {
    private object Keys {
        val DEFAULT_INPUT_MODE = stringPreferencesKey("default_input_mode")
        val DEFAULT_TEMPLATE = stringPreferencesKey("default_template")
        val DEFAULT_PAGE_SIZE = stringPreferencesKey("default_page_size")
        val DEFAULT_PAGE_LANDSCAPE = booleanPreferencesKey("default_page_landscape")
        val DEFAULT_PAPER_COLOR_ARGB = longPreferencesKey("default_paper_color_argb")
        val DEFAULT_TEMPLATE_DENSITY = androidx.datastore.preferences.core.intPreferencesKey("default_template_density")
        val DEFAULT_TEMPLATE_LINE_WIDTH = androidx.datastore.preferences.core.floatPreferencesKey("default_template_line_width")
        val DEFAULT_CUSTOM_TEMPLATE_PATH = stringPreferencesKey("default_custom_template_path")
        val CUSTOM_TEMPLATES_JSON = stringPreferencesKey("custom_templates_json")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_HIDE_TOOLBAR = booleanPreferencesKey("auto_hide_toolbar")
        val PRESSURE_ENABLED = booleanPreferencesKey("pressure_enabled")
        val PALM_REJECTION = booleanPreferencesKey("palm_rejection_enabled")
        val TWO_FINGER_TAP = stringPreferencesKey("two_finger_tap_action")
        val THREE_FINGER_TAP = stringPreferencesKey("three_finger_tap_action")
        val DOUBLE_TAP_ACTION = stringPreferencesKey("double_tap_action")
        val STYLUS_DOUBLE_CLICK = stringPreferencesKey("stylus_double_click")
        val STYLUS_HOLD = stringPreferencesKey("stylus_hold")
        val STYLUS_PRIMARY = stringPreferencesKey("stylus_primary")
        val STYLUS_SQUEEZE = stringPreferencesKey("stylus_squeeze")
        val CUSTOM_THICKNESSES = stringPreferencesKey("custom_thicknesses")
        val FAVOURITE_COLORS = stringPreferencesKey("favourite_colors")
        val RECENT_COLORS = stringPreferencesKey("recent_colors")
        val AI_CONSENT = booleanPreferencesKey("ai_consent_granted")
        val CLIPBOARD_PRIVACY = booleanPreferencesKey("clipboard_privacy_confirm")
        val REWARDED_EXPIRY_MS = longPreferencesKey("rewarded_pass_expiry_ms")
        val FOLDERS_JSON = stringPreferencesKey("notebook_folders_json")
        val PEN_CONFIGS_JSON = stringPreferencesKey("pen_configs_json")
        val FAVOURITE_COLLECTIONS = stringPreferencesKey("favourite_colour_collections")
        val ACTIVE_TOOLBAR_COLORS = stringPreferencesKey("active_toolbar_colors")
        val ACTIVE_COLLECTION_ID = stringPreferencesKey("active_colour_collection_id")
        val MARKETPLACE_TOOL_EXPIRIES = stringPreferencesKey("marketplace_tool_expiries")
        val MARKETPLACE_TEMPLATES = stringPreferencesKey("marketplace_unlocked_templates")
        val SAVED_SHAPE_PRESETS_JSON = stringPreferencesKey("saved_shape_presets_json")
        val ERASER_MODE = stringPreferencesKey("eraser_mode")
        val ERASER_SIZE = androidx.datastore.preferences.core.floatPreferencesKey("eraser_size")
        val ERASE_LOCKED_OBJECTS = booleanPreferencesKey("erase_locked_objects")
        val ERASE_INK_STROKES = booleanPreferencesKey("erase_ink_strokes")
        val ERASE_HIGHLIGHTER_ONLY = booleanPreferencesKey("erase_highlighter_only")
        val ERASE_SHAPES = booleanPreferencesKey("erase_shapes")
        val AUTO_SWITCH_BACK_ERASER = booleanPreferencesKey("auto_switch_back_eraser")
        val ERASER_PRESET_SIZES = stringPreferencesKey("eraser_preset_sizes")
        val TAPE_DRAW_MODE = stringPreferencesKey("tape_draw_mode")
        val TAPE_PATTERN = stringPreferencesKey("tape_pattern")
        val TAPE_THICKNESS = androidx.datastore.preferences.core.floatPreferencesKey("tape_thickness")
        val TAPE_COLOR_ARGB = longPreferencesKey("tape_color_argb")
    }

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val folderListType = Types.newParameterizedType(List::class.java, NotebookFolder::class.java)
    private val folderAdapter = moshi.adapter<List<NotebookFolder>>(folderListType)
    private val customTmplListType = Types.newParameterizedType(List::class.java, CustomTemplateEntry::class.java)
    private val customTmplAdapter = moshi.adapter<List<CustomTemplateEntry>>(customTmplListType)
    private val penMapType = Types.newParameterizedType(Map::class.java, String::class.java, PenInstrumentConfig::class.java)
    private val penMapAdapter = moshi.adapter<Map<String, PenInstrumentConfig>>(penMapType)
    private val longMapType = Types.newParameterizedType(Map::class.java, String::class.java, Long::class.javaObjectType)
    private val longMapAdapter = moshi.adapter<Map<String, Long>>(longMapType)
    private val shapePresetListType = Types.newParameterizedType(List::class.java, SavedShapePreset::class.java)
    private val shapePresetAdapter = moshi.adapter<List<SavedShapePreset>>(shapePresetListType)

    private fun defaultFolders(): List<NotebookFolder> = listOf(
        NotebookFolder(id = "fld_bio", name = "Biology", subject = "BIOLOGY", accentHex = 0xFFF43F5EL, isFavourite = false),
        NotebookFolder(id = "fld_phys", name = "Physics", subject = "PHYSICS", accentHex = 0xFF7C3AEDL, isFavourite = false),
        NotebookFolder(id = "fld_chem", name = "Chemistry", subject = "CHEMISTRY", accentHex = 0xFF10B981L, isFavourite = false)
    )

    val settingsFlow: Flow<WorkspaceSettingsState> = context.workspaceDataStore.data.map { prefs ->
        val inputMode = prefs[Keys.DEFAULT_INPUT_MODE]?.let {
            runCatching { InputMode.valueOf(it) }.getOrNull()
        } ?: InputMode.FINGER
        val template = prefs[Keys.DEFAULT_TEMPLATE]?.let {
            runCatching { PaperTemplate.valueOf(it) }.getOrNull()
        } ?: PaperTemplate.BLANK
        val defaultPageSize = prefs[Keys.DEFAULT_PAGE_SIZE]?.let {
            runCatching { PageSizePreset.valueOf(it) }.getOrNull()
        } ?: PageSizePreset.A4
        val customTemplates = prefs[Keys.CUSTOM_TEMPLATES_JSON]?.let { raw ->
            runCatching { customTmplAdapter.fromJson(raw) }.getOrNull()
        }.orEmpty()
        val themeMode = prefs[Keys.THEME_MODE]?.let {
            runCatching { AppThemeMode.valueOf(it) }.getOrNull()
        } ?: AppThemeMode.NAVY_VIOLET

        val parsedThicknesses = prefs[Keys.CUSTOM_THICKNESSES]
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull()?.coerceIn(1f, 32f) }
            ?.takeIf { it.size == 3 }
            ?: listOf(3f, 7f, 14f)

        val favColors = parseColorList(prefs[Keys.FAVOURITE_COLORS])
            ?: listOf(0xFF111827L, 0xFF7C3AEDL, 0xFF2563EBL, 0xFFEC4899L)

        val recentColors = parseColorList(prefs[Keys.RECENT_COLORS])
            ?: listOf(0xFF111827L, 0xFFEC4899L, 0xFF2563EBL, 0xFF10B981L, 0xFFF59E0BL)

        val storedPenMap = prefs[Keys.PEN_CONFIGS_JSON]?.let { raw ->
            runCatching { penMapAdapter.fromJson(raw) }.getOrNull()
        }.orEmpty()
        val penConfigs = PenVariant.entries.associateWith { variant ->
            storedPenMap[variant.name] ?: PenInstrumentConfig.defaultFor(variant)
        }

        val favCollections = prefs[Keys.FAVOURITE_COLLECTIONS]?.let { raw ->
            if (raw.isBlank()) emptySet() else raw.split(",").filter { it.isNotBlank() }.toSet()
        } ?: setOf("dreamy_skies", "study_pro")

        val toolExpiries = prefs[Keys.MARKETPLACE_TOOL_EXPIRIES]?.let { raw ->
            runCatching { longMapAdapter.fromJson(raw) }.getOrNull()
        }.orEmpty()

        val unlockedTemplates = prefs[Keys.MARKETPLACE_TEMPLATES]?.let { raw ->
            if (raw.isBlank()) emptySet() else raw.split(",").filter { it.isNotBlank() }.toSet()
        }.orEmpty()

        val activeToolbarColors = parseColorList(prefs[Keys.ACTIVE_TOOLBAR_COLORS])
            ?.takeIf { it.size == 5 }
            ?: listOf(0xFF111827L, 0xFFEC4899L, 0xFF2563EBL, 0xFF10B981L, 0xFFF59E0BL)
        val activeCollectionId = prefs[Keys.ACTIVE_COLLECTION_ID]?.takeIf { it.isNotBlank() }
        val savedShapePresets = prefs[Keys.SAVED_SHAPE_PRESETS_JSON]?.let { raw ->
            runCatching { shapePresetAdapter.fromJson(raw) }.getOrNull()
        }.orEmpty()
        val eraserMode = prefs[Keys.ERASER_MODE]?.let {
            runCatching { EraserMode.valueOf(it) }.getOrNull()
        } ?: EraserMode.STROKE
        val eraserPresets = prefs[Keys.ERASER_PRESET_SIZES]
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull()?.coerceIn(8f, 72f) }
            ?.takeIf { it.size == 3 }
            ?: listOf(14f, 28f, 48f)
        val tapeDrawMode = prefs[Keys.TAPE_DRAW_MODE]?.let {
            runCatching { TapeDrawMode.valueOf(it) }.getOrNull()
        } ?: TapeDrawMode.FREE_STRIP
        val tapePattern = prefs[Keys.TAPE_PATTERN]?.let {
            runCatching { TapePattern.valueOf(it) }.getOrNull()
        } ?: TapePattern.SOLID

        WorkspaceSettingsState(
            defaultInputMode = inputMode,
            defaultTemplate = template,
            defaultPageSize = defaultPageSize,
            defaultPageIsLandscape = prefs[Keys.DEFAULT_PAGE_LANDSCAPE] ?: false,
            defaultPaperColorArgb = prefs[Keys.DEFAULT_PAPER_COLOR_ARGB] ?: 0xFFFFFFFFL,
            defaultTemplateDensity = (prefs[Keys.DEFAULT_TEMPLATE_DENSITY] ?: 5).coerceIn(1, 10),
            defaultTemplateLineWidth = (prefs[Keys.DEFAULT_TEMPLATE_LINE_WIDTH] ?: templateLineWidthFromLevel(5)).coerceIn(0.4f, 3.0f),
            defaultCustomTemplatePath = prefs[Keys.DEFAULT_CUSTOM_TEMPLATE_PATH]?.takeIf { it.isNotBlank() },
            customTemplates = customTemplates,
            themeMode = themeMode,
            autoHideToolbarOnWrite = prefs[Keys.AUTO_HIDE_TOOLBAR] ?: false,
            pressureSensitivityEnabled = prefs[Keys.PRESSURE_ENABLED] ?: true,
            palmRejectionEnabled = prefs[Keys.PALM_REJECTION] ?: true,
            twoFingerTapAction = prefs[Keys.TWO_FINGER_TAP]?.let { runCatching { GestureAction.valueOf(it) }.getOrNull() }
                ?: GestureAction.UNDO,
            threeFingerTapAction = prefs[Keys.THREE_FINGER_TAP]?.let { runCatching { GestureAction.valueOf(it) }.getOrNull() }
                ?: GestureAction.REDO,
            singleFingerDoubleTapAction = prefs[Keys.DOUBLE_TAP_ACTION]?.let { runCatching { GestureAction.valueOf(it) }.getOrNull() }
                ?: GestureAction.ZOOM_RESET,
            stylusDoubleClickAction = prefs[Keys.STYLUS_DOUBLE_CLICK]?.let { runCatching { StylusButtonAction.valueOf(it) }.getOrNull() }
                ?: StylusButtonAction.SWITCH_ERASER,
            stylusHoldAction = prefs[Keys.STYLUS_HOLD]?.let { runCatching { StylusButtonAction.valueOf(it) }.getOrNull() }
                ?: StylusButtonAction.SWITCH_LASSO,
            stylusPrimaryClickAction = prefs[Keys.STYLUS_PRIMARY]?.let { runCatching { StylusButtonAction.valueOf(it) }.getOrNull() }
                ?: StylusButtonAction.LAST_TOOL,
            stylusSqueezeAction = prefs[Keys.STYLUS_SQUEEZE]?.let { runCatching { StylusButtonAction.valueOf(it) }.getOrNull() }
                ?: StylusButtonAction.SWITCH_COLOR,
            customThicknesses = parsedThicknesses,
            favouriteColors = favColors,
            recentColors = recentColors,
            aiExternalDataConsentGranted = prefs[Keys.AI_CONSENT] ?: false,
            clipboardPrivacyConfirm = prefs[Keys.CLIPBOARD_PRIVACY] ?: true,
            rewardedPassExpiresAtMs = prefs[Keys.REWARDED_EXPIRY_MS] ?: 0L,
            penConfigs = penConfigs,
            favouriteCollectionIds = favCollections,
            activeToolbarColors = activeToolbarColors,
            activeColourCollectionId = activeCollectionId,
            marketplaceToolExpiries = toolExpiries,
            marketplaceUnlockedTemplates = unlockedTemplates,
            savedShapePresets = savedShapePresets,
            eraserMode = eraserMode,
            eraserSize = (prefs[Keys.ERASER_SIZE] ?: 28f).coerceIn(10f, 72f),
            eraseLockedObjects = prefs[Keys.ERASE_LOCKED_OBJECTS] ?: false,
            eraseInkStrokes = prefs[Keys.ERASE_INK_STROKES] ?: true,
            eraseHighlighterOnly = prefs[Keys.ERASE_HIGHLIGHTER_ONLY] ?: false,
            eraseShapes = prefs[Keys.ERASE_SHAPES] ?: true,
            autoSwitchBackToPreviousTool = prefs[Keys.AUTO_SWITCH_BACK_ERASER] ?: false,
            eraserPresetSizes = eraserPresets,
            tapeDrawMode = tapeDrawMode,
            tapePattern = tapePattern,
            tapeThickness = (prefs[Keys.TAPE_THICKNESS] ?: 34f).coerceIn(16f, 84f),
            tapeColorArgb = prefs[Keys.TAPE_COLOR_ARGB] ?: 0xFF38BDF8L
        )
    }

    val foldersFlow: Flow<List<NotebookFolder>> = context.workspaceDataStore.data.map { prefs ->
        val raw = prefs[Keys.FOLDERS_JSON]
        if (raw.isNullOrBlank()) defaultFolders()
        else runCatching { folderAdapter.fromJson(raw) }.getOrNull() ?: defaultFolders()
    }

    private fun readFolders(raw: String?): List<NotebookFolder> {
        if (raw.isNullOrBlank()) return defaultFolders()
        return runCatching { folderAdapter.fromJson(raw) }.getOrNull() ?: defaultFolders()
    }

    suspend fun addFolder(name: String): NotebookFolder {
        val folder = NotebookFolder(
            id = "fld_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { "New Folder" },
            subject = name.trim().uppercase().take(12).ifBlank { "NOTES" },
            accentHex = 0xFF7C3AEDL,
            isFavourite = false,
            isTrashed = false,
            updatedAtMs = System.currentTimeMillis()
        )
        context.workspaceDataStore.edit { prefs ->
            val current = readFolders(prefs[Keys.FOLDERS_JSON])
            prefs[Keys.FOLDERS_JSON] = folderAdapter.toJson(current + folder)
        }
        return folder
    }

    suspend fun renameFolder(folderId: String, newName: String) {
        val clean = newName.trim().take(60)
        if (clean.isEmpty()) return
        context.workspaceDataStore.edit { prefs ->
            val updated = readFolders(prefs[Keys.FOLDERS_JSON]).map { f ->
                if (f.id == folderId) f.copy(name = clean, updatedAtMs = System.currentTimeMillis()) else f
            }
            prefs[Keys.FOLDERS_JSON] = folderAdapter.toJson(updated)
        }
    }

    suspend fun toggleFolderFavourite(folderId: String) {
        context.workspaceDataStore.edit { prefs ->
            val updated = readFolders(prefs[Keys.FOLDERS_JSON]).map { f ->
                if (f.id == folderId) f.copy(isFavourite = !f.isFavourite, updatedAtMs = System.currentTimeMillis()) else f
            }
            prefs[Keys.FOLDERS_JSON] = folderAdapter.toJson(updated)
        }
    }

    suspend fun trashFolder(folderId: String) {
        context.workspaceDataStore.edit { prefs ->
            val updated = readFolders(prefs[Keys.FOLDERS_JSON]).map { f ->
                if (f.id == folderId) f.copy(isTrashed = true, updatedAtMs = System.currentTimeMillis()) else f
            }
            prefs[Keys.FOLDERS_JSON] = folderAdapter.toJson(updated)
        }
    }

    suspend fun restoreFolder(folderId: String) {
        context.workspaceDataStore.edit { prefs ->
            val updated = readFolders(prefs[Keys.FOLDERS_JSON]).map { f ->
                if (f.id == folderId) f.copy(isTrashed = false, updatedAtMs = System.currentTimeMillis()) else f
            }
            prefs[Keys.FOLDERS_JSON] = folderAdapter.toJson(updated)
        }
    }

    suspend fun deleteFolderForever(folderId: String) {
        context.workspaceDataStore.edit { prefs ->
            val updated = readFolders(prefs[Keys.FOLDERS_JSON]).filterNot { it.id == folderId }
            prefs[Keys.FOLDERS_JSON] = folderAdapter.toJson(updated)
        }
    }

    suspend fun setPenConfig(variant: PenVariant, config: PenInstrumentConfig) {
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.PEN_CONFIGS_JSON]?.let {
                runCatching { penMapAdapter.fromJson(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            current[variant.name] = config
            prefs[Keys.PEN_CONFIGS_JSON] = penMapAdapter.toJson(current)
        }
    }

    suspend fun resetPenConfig(variant: PenVariant) {
        setPenConfig(variant, PenInstrumentConfig.defaultFor(variant))
    }

    suspend fun toggleFavouriteCollection(collectionId: String) {
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.FAVOURITE_COLLECTIONS]?.let { raw ->
                if (raw.isBlank()) emptySet() else raw.split(",").filter { it.isNotBlank() }.toSet()
            } ?: setOf("dreamy_skies", "study_pro")
            val updated = if (collectionId in current) current - collectionId else current + collectionId
            prefs[Keys.FAVOURITE_COLLECTIONS] = updated.joinToString(",")
        }
    }

    suspend fun setActiveToolbarPalette(colors: List<Long>, collectionId: String?) {
        val five = colors.take(5)
        if (five.size < 5) return
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_TOOLBAR_COLORS] = five.joinToString(",")
            if (collectionId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_COLLECTION_ID)
            } else {
                prefs[Keys.ACTIVE_COLLECTION_ID] = collectionId
            }
        }
    }

    suspend fun grantMarketplaceToolPass(toolId: String, nowMs: Long = System.currentTimeMillis()) {
        val expiry = nowMs + 24L * 60L * 60L * 1000L
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.MARKETPLACE_TOOL_EXPIRIES]?.let {
                runCatching { longMapAdapter.fromJson(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            current[toolId] = expiry
            prefs[Keys.MARKETPLACE_TOOL_EXPIRIES] = longMapAdapter.toJson(current)
        }
    }

    suspend fun unlockMarketplaceTemplate(templateId: String) {
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.MARKETPLACE_TEMPLATES]?.let { raw ->
                if (raw.isBlank()) emptySet() else raw.split(",").filter { it.isNotBlank() }.toSet()
            } ?: emptySet()
            prefs[Keys.MARKETPLACE_TEMPLATES] = (current + templateId).joinToString(",")
        }
    }

    suspend fun setDefaultInputMode(mode: InputMode) {
        context.workspaceDataStore.edit { it[Keys.DEFAULT_INPUT_MODE] = mode.name }
    }

    suspend fun setDefaultTemplate(template: PaperTemplate) {
        context.workspaceDataStore.edit { it[Keys.DEFAULT_TEMPLATE] = template.name }
    }

    suspend fun setDefaultTemplateBundle(
        template: PaperTemplate,
        sizePreset: PageSizePreset,
        isLandscape: Boolean,
        paperColorArgb: Long,
        density: Int,
        lineWidth: Float,
        customTemplatePath: String?
    ) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_TEMPLATE] = template.name
            prefs[Keys.DEFAULT_PAGE_SIZE] = sizePreset.name
            prefs[Keys.DEFAULT_PAGE_LANDSCAPE] = isLandscape
            prefs[Keys.DEFAULT_PAPER_COLOR_ARGB] = paperColorArgb
            prefs[Keys.DEFAULT_TEMPLATE_DENSITY] = density.coerceIn(1, 10)
            prefs[Keys.DEFAULT_TEMPLATE_LINE_WIDTH] = lineWidth.coerceIn(0.4f, 3.0f)
            if (customTemplatePath.isNullOrBlank()) {
                prefs.remove(Keys.DEFAULT_CUSTOM_TEMPLATE_PATH)
            } else {
                prefs[Keys.DEFAULT_CUSTOM_TEMPLATE_PATH] = customTemplatePath
            }
        }
    }

    suspend fun addCustomTemplate(entry: CustomTemplateEntry) {
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_TEMPLATES_JSON]?.let { raw ->
                runCatching { customTmplAdapter.fromJson(raw) }.getOrNull()
            }.orEmpty()
            val updated = (listOf(entry) + current.filterNot { it.id == entry.id }).take(24)
            prefs[Keys.CUSTOM_TEMPLATES_JSON] = customTmplAdapter.toJson(updated)
        }
    }

    suspend fun removeCustomTemplate(id: String) {
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_TEMPLATES_JSON]?.let { raw ->
                runCatching { customTmplAdapter.fromJson(raw) }.getOrNull()
            }.orEmpty()
            val updated = current.filterNot { it.id == id }
            prefs[Keys.CUSTOM_TEMPLATES_JSON] = customTmplAdapter.toJson(updated)
        }
    }

    suspend fun addSavedShapePreset(preset: SavedShapePreset) {
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_SHAPE_PRESETS_JSON]?.let { raw ->
                runCatching { shapePresetAdapter.fromJson(raw) }.getOrNull()
            }.orEmpty()
            val updated = (listOf(preset) + current.filterNot { it.id == preset.id }).take(30)
            prefs[Keys.SAVED_SHAPE_PRESETS_JSON] = shapePresetAdapter.toJson(updated)
        }
    }

    suspend fun removeSavedShapePreset(id: String) {
        context.workspaceDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_SHAPE_PRESETS_JSON]?.let { raw ->
                runCatching { shapePresetAdapter.fromJson(raw) }.getOrNull()
            }.orEmpty()
            val updated = current.filterNot { it.id == id }
            prefs[Keys.SAVED_SHAPE_PRESETS_JSON] = shapePresetAdapter.toJson(updated)
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.workspaceDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoHideToolbar(enabled: Boolean) {
        context.workspaceDataStore.edit { it[Keys.AUTO_HIDE_TOOLBAR] = enabled }
    }

    suspend fun setPressureSensitivity(enabled: Boolean) {
        context.workspaceDataStore.edit { it[Keys.PRESSURE_ENABLED] = enabled }
    }

    suspend fun setPalmRejection(enabled: Boolean) {
        context.workspaceDataStore.edit { it[Keys.PALM_REJECTION] = enabled }
    }

    suspend fun setTwoFingerTapAction(action: GestureAction) {
        context.workspaceDataStore.edit { it[Keys.TWO_FINGER_TAP] = action.name }
    }

    suspend fun setThreeFingerTapAction(action: GestureAction) {
        context.workspaceDataStore.edit { it[Keys.THREE_FINGER_TAP] = action.name }
    }

    suspend fun setDoubleTapAction(action: GestureAction) {
        context.workspaceDataStore.edit { it[Keys.DOUBLE_TAP_ACTION] = action.name }
    }

    suspend fun setStylusDoubleClickAction(action: StylusButtonAction) {
        context.workspaceDataStore.edit { it[Keys.STYLUS_DOUBLE_CLICK] = action.name }
    }

    suspend fun setStylusHoldAction(action: StylusButtonAction) {
        context.workspaceDataStore.edit { it[Keys.STYLUS_HOLD] = action.name }
    }

    suspend fun setStylusPrimaryClickAction(action: StylusButtonAction) {
        context.workspaceDataStore.edit { it[Keys.STYLUS_PRIMARY] = action.name }
    }

    suspend fun setStylusSqueezeAction(action: StylusButtonAction) {
        context.workspaceDataStore.edit { it[Keys.STYLUS_SQUEEZE] = action.name }
    }

    suspend fun setCustomThickness(slotIndex: Int, widthPx: Float) {
        context.workspaceDataStore.edit { prefs ->
            val current = (prefs[Keys.CUSTOM_THICKNESSES]
                ?.split(",")
                ?.mapNotNull { it.toFloatOrNull() }
                ?.takeIf { it.size == 3 }
                ?: listOf(3f, 7f, 14f)).toMutableList()
            if (slotIndex in current.indices) {
                current[slotIndex] = widthPx.coerceIn(1f, 32f)
                prefs[Keys.CUSTOM_THICKNESSES] = current.joinToString(",")
            }
        }
    }

    suspend fun addRecentColor(argb: Long) {
        context.workspaceDataStore.edit { prefs ->
            val current = parseColorList(prefs[Keys.RECENT_COLORS]) ?: emptyList()
            val updated = (listOf(argb) + current.filterNot { it == argb }).take(8)
            prefs[Keys.RECENT_COLORS] = updated.joinToString(",")
        }
    }

    suspend fun clearRecentColors() {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.RECENT_COLORS] = ""
        }
    }

    suspend fun toggleFavouriteColor(argb: Long) {
        context.workspaceDataStore.edit { prefs ->
            val current = parseColorList(prefs[Keys.FAVOURITE_COLORS]) ?: emptyList()
            val updated = if (argb in current) current - argb else (listOf(argb) + current).take(12)
            prefs[Keys.FAVOURITE_COLORS] = updated.joinToString(",")
        }
    }

    suspend fun setAiConsentGranted(granted: Boolean) {
        context.workspaceDataStore.edit { it[Keys.AI_CONSENT] = granted }
    }

    suspend fun setClipboardPrivacy(confirm: Boolean) {
        context.workspaceDataStore.edit { it[Keys.CLIPBOARD_PRIVACY] = confirm }
    }

    suspend fun grantRewarded24hPass(nowMs: Long = System.currentTimeMillis()) {
        val expiry = nowMs + 24L * 60L * 60L * 1000L
        context.workspaceDataStore.edit { it[Keys.REWARDED_EXPIRY_MS] = expiry }
    }

    suspend fun setEraserMode(mode: EraserMode) {
        context.workspaceDataStore.edit { it[Keys.ERASER_MODE] = mode.name }
    }

    suspend fun setEraserSize(size: Float) {
        context.workspaceDataStore.edit { it[Keys.ERASER_SIZE] = size.coerceIn(10f, 72f) }
    }

    suspend fun setEraseLockedObjects(enabled: Boolean) {
        context.workspaceDataStore.edit { it[Keys.ERASE_LOCKED_OBJECTS] = enabled }
    }

    suspend fun setEraseInkStrokes(enabled: Boolean) {
        context.workspaceDataStore.edit { it[Keys.ERASE_INK_STROKES] = enabled }
    }

    suspend fun setEraseHighlighterOnly(enabled: Boolean) {
        context.workspaceDataStore.edit { it[Keys.ERASE_HIGHLIGHTER_ONLY] = enabled }
    }

    suspend fun setEraseShapes(enabled: Boolean) {
        context.workspaceDataStore.edit { it[Keys.ERASE_SHAPES] = enabled }
    }

    suspend fun setAutoSwitchBackToPreviousTool(enabled: Boolean) {
        context.workspaceDataStore.edit { it[Keys.AUTO_SWITCH_BACK_ERASER] = enabled }
    }

    suspend fun setTapeDrawMode(mode: TapeDrawMode) {
        context.workspaceDataStore.edit { it[Keys.TAPE_DRAW_MODE] = mode.name }
    }

    suspend fun setTapePattern(pattern: TapePattern) {
        context.workspaceDataStore.edit { it[Keys.TAPE_PATTERN] = pattern.name }
    }

    suspend fun setTapeThickness(thickness: Float) {
        context.workspaceDataStore.edit { it[Keys.TAPE_THICKNESS] = thickness.coerceIn(16f, 84f) }
    }

    suspend fun setTapeColorArgb(colorArgb: Long) {
        context.workspaceDataStore.edit { it[Keys.TAPE_COLOR_ARGB] = colorArgb }
    }

    private fun parseColorList(raw: String?): List<Long>? {
        if (raw == null) return null
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.toLongOrNull() }
    }
}
